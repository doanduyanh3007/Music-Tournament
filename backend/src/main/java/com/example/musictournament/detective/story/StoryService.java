package com.example.musictournament.detective.story;

import com.example.musictournament.detective.cases.CaseVersionGuardService;
import com.example.musictournament.detective.cases.VersionContentCloner;
import com.example.musictournament.detective.character.CaseCharacterRepository;
import com.example.musictournament.detective.common.CaseAuditService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class StoryService implements VersionContentCloner {

    private final CaseHypothesisRepository hypothesisRepo;
    private final CaseCharacterRepository characterRepo;
    private final CaseVersionGuardService versionGuard;
    private final CaseAuditService auditService;

    public StoryService(
            CaseHypothesisRepository hypothesisRepo,
            CaseCharacterRepository characterRepo,
            CaseVersionGuardService versionGuard,
            CaseAuditService auditService
    ) {
        this.hypothesisRepo = hypothesisRepo;
        this.characterRepo = characterRepo;
        this.versionGuard = versionGuard;
        this.auditService = auditService;
    }

    public record HypothesisUpsertRequest(
            @Size(max = 40) String hypothesisCode,
            @NotBlank(message = "Tiêu đề giả thuyết không được để trống") @Size(max = 180) String title,
            @NotBlank(message = "Mô tả giả thuyết không được để trống") String description,
            @Size(max = 40) String suspectCharCode,
            boolean competingHypothesis
    ) {}

    public record HypothesisDto(
            Long id,
            Long caseId,
            Long versionId,
            String hypothesisCode,
            String title,
            String description,
            String suspectCharCode,
            boolean competingHypothesis,
            Instant createdAt
    ) {}

    @Transactional(readOnly = true)
    public List<HypothesisDto> listHypotheses(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        return hypothesisRepo.findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(caseId, ctx.version().getId())
                .stream().map(this::toDto).toList();
    }

    @Transactional
    public HypothesisDto createHypothesis(Long caseId, Long versionId, HypothesisUpsertRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String code = resolveCode(caseId, verId, req.hypothesisCode());

        CaseHypothesis h = new CaseHypothesis();
        h.setCaseId(caseId);
        h.setVersionId(verId);
        h.setHypothesisCode(code);
        applyFields(h, caseId, verId, req);
        h = hypothesisRepo.save(h);

        auditService.record(caseId, verId, "HYPOTHESIS_CREATED", "case_hypotheses",
                Map.of("hypothesisCode", code), false);
        return toDto(h);
    }

    @Transactional
    public HypothesisDto updateHypothesis(Long caseId, Long hypothesisId, HypothesisUpsertRequest req) {
        CaseHypothesis h = hypothesisRepo.findById(hypothesisId)
                .filter(item -> item.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy giả thuyết #" + hypothesisId));
        versionGuard.requireEditableVersion(caseId, h.getVersionId());
        applyFields(h, caseId, h.getVersionId(), req);
        h = hypothesisRepo.save(h);

        auditService.record(caseId, h.getVersionId(), "HYPOTHESIS_UPDATED", "case_hypotheses",
                Map.of("hypothesisCode", h.getHypothesisCode()), false);
        return toDto(h);
    }

    @Transactional
    public void deleteHypothesis(Long caseId, Long hypothesisId) {
        CaseHypothesis h = hypothesisRepo.findById(hypothesisId)
                .filter(item -> item.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy giả thuyết #" + hypothesisId));
        versionGuard.requireEditableVersion(caseId, h.getVersionId());
        hypothesisRepo.delete(h);
    }

    @Override
    @Transactional
    public void cloneVersionContent(Long caseId, Long sourceVersionId, Long targetVersionId) {
        for (CaseHypothesis src : hypothesisRepo.findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(caseId, sourceVersionId)) {
            CaseHypothesis copy = new CaseHypothesis();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setHypothesisCode(src.getHypothesisCode());
            copy.setTitle(src.getTitle());
            copy.setDescription(src.getDescription());
            copy.setSuspectCharCode(src.getSuspectCharCode());
            copy.setCompetingHypothesis(src.isCompetingHypothesis());
            hypothesisRepo.save(copy);
        }
    }

    private void applyFields(CaseHypothesis h, Long caseId, Long verId, HypothesisUpsertRequest req) {
        h.setTitle(req.title().trim());
        h.setDescription(req.description().trim());
        if (req.suspectCharCode() != null && !req.suspectCharCode().isBlank()) {
            String charCode = req.suspectCharCode().trim().toUpperCase(Locale.ROOT);
            if (!characterRepo.existsByCaseIdAndVersionIdAndCharCodeIgnoreCase(caseId, verId, charCode)) {
                throw new IllegalArgumentException("Mã nhân vật '" + charCode + "' không tồn tại ở phiên bản này.");
            }
            h.setSuspectCharCode(charCode);
        } else {
            h.setSuspectCharCode(null);
        }
        h.setCompetingHypothesis(req.competingHypothesis());
    }

    private String resolveCode(Long caseId, Long versionId, String requested) {
        if (requested != null && !requested.isBlank()) {
            String clean = requested.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
            if (clean.length() < 2) {
                throw new IllegalArgumentException("Mã giả thuyết phải có ít nhất 2 ký tự.");
            }
            if (hypothesisRepo.existsByCaseIdAndVersionIdAndHypothesisCodeIgnoreCase(caseId, versionId, clean)) {
                throw new IllegalArgumentException("Mã giả thuyết '" + clean + "' đã tồn tại.");
            }
            return clean;
        }
        int seq = hypothesisRepo.findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(caseId, versionId).size() + 1;
        String candidate = String.format("HYP-%02d", seq);
        while (hypothesisRepo.existsByCaseIdAndVersionIdAndHypothesisCodeIgnoreCase(caseId, versionId, candidate)) {
            seq++;
            candidate = String.format("HYP-%02d", seq);
        }
        return candidate;
    }

    private HypothesisDto toDto(CaseHypothesis h) {
        return new HypothesisDto(h.getId(), h.getCaseId(), h.getVersionId(), h.getHypothesisCode(),
                h.getTitle(), h.getDescription(), h.getSuspectCharCode(),
                h.isCompetingHypothesis(), h.getCreatedAt());
    }
}
