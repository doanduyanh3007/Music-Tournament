package com.example.musictournament.detective.character;

import com.example.musictournament.detective.cases.CaseVersionGuardService;
import com.example.musictournament.detective.cases.DetectiveCase;
import com.example.musictournament.detective.cases.DetectiveCaseRepository;
import com.example.musictournament.detective.cases.VersionContentCloner;
import com.example.musictournament.detective.common.CaseAuditService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
public class CharacterService implements VersionContentCloner {

    private final CaseCharacterRepository charRepo;
    private final CaseRelationshipRepository relRepo;
    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionGuardService versionGuard;
    private final CaseAuditService auditService;

    public CharacterService(
            CaseCharacterRepository charRepo,
            CaseRelationshipRepository relRepo,
            DetectiveCaseRepository caseRepo,
            CaseVersionGuardService versionGuard,
            CaseAuditService auditService
    ) {
        this.charRepo = charRepo;
        this.relRepo = relRepo;
        this.caseRepo = caseRepo;
        this.versionGuard = versionGuard;
        this.auditService = auditService;
    }

    public record CharacterUpsertRequest(
            @Size(max = 40) String charCode,
            @NotBlank(message = "Tên nhân vật không được để trống") @Size(max = 120) String name,
            @NotNull CaseCharacter.CharacterRoleType roleType,
            @Size(max = 120) String occupation,
            @NotBlank(message = "Tiểu sử công khai không được để trống") String publicBio,
            String alibiSummary,
            @Size(max = 500) String avatarUrl
    ) {}

    public record RelationshipCreateRequest(
            @NotBlank(message = "Mã nhân vật nguồn không được để trống") String fromCharCode,
            @NotBlank(message = "Mã nhân vật đích không được để trống") String toCharCode,
            @NotBlank(message = "Loại quan hệ không được để trống") @Size(max = 60) String relationType,
            @NotBlank(message = "Mô tả quan hệ không được để trống") String publicDescription
    ) {}

    public record CharacterDto(
            Long id,
            Long caseId,
            Long versionId,
            String charCode,
            String name,
            CaseCharacter.CharacterRoleType roleType,
            String occupation,
            String publicBio,
            String alibiSummary,
            String avatarUrl,
            Instant createdAt
    ) {}

    public record RelationshipDto(
            Long id,
            Long caseId,
            Long versionId,
            String fromCharCode,
            String toCharCode,
            String relationType,
            String publicDescription,
            Instant createdAt
    ) {}

    @Transactional(readOnly = true)
    public List<CharacterDto> listCharacters(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        return charRepo.findByCaseIdAndVersionIdOrderByCharCodeAsc(caseId, ctx.version().getId()).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public CharacterDto createCharacter(Long caseId, Long versionId, CharacterUpsertRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String code = resolveCode(caseId, verId, req.charCode());

        CaseCharacter c = new CaseCharacter();
        c.setCaseId(caseId);
        c.setVersionId(verId);
        c.setCharCode(code);
        applyFields(c, req);
        c = charRepo.save(c);

        syncSuspectCount(ctx.detectiveCase(), verId);
        auditService.record(caseId, verId, "CHARACTER_CREATED", "case_characters",
                Map.of("charCode", code, "roleType", c.getRoleType().name()), false);
        return toDto(c);
    }

    @Transactional
    public CharacterDto updateCharacter(Long caseId, Long charId, CharacterUpsertRequest req) {
        CaseCharacter c = charRepo.findById(charId)
                .filter(ch -> ch.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân vật #" + charId));
        var ctx = versionGuard.requireEditableVersion(caseId, c.getVersionId());

        applyFields(c, req);
        c = charRepo.save(c);
        syncSuspectCount(ctx.detectiveCase(), c.getVersionId());
        auditService.record(caseId, c.getVersionId(), "CHARACTER_UPDATED", "case_characters",
                Map.of("charCode", c.getCharCode()), false);
        return toDto(c);
    }

    @Transactional
    public void deleteCharacter(Long caseId, Long charId) {
        CaseCharacter c = charRepo.findById(charId)
                .filter(ch -> ch.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân vật #" + charId));
        var ctx = versionGuard.requireEditableVersion(caseId, c.getVersionId());
        Long verId = c.getVersionId();
        String code = c.getCharCode();

        List<CaseRelationship> linkedRels = relRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, verId).stream()
                .filter(r -> r.getFromCharCode().equalsIgnoreCase(code) || r.getToCharCode().equalsIgnoreCase(code))
                .toList();
        relRepo.deleteAll(linkedRels);
        charRepo.delete(c);

        syncSuspectCount(ctx.detectiveCase(), verId);
        auditService.record(caseId, verId, "CHARACTER_DELETED", "case_characters",
                Map.of("charCode", code), false);
    }

    @Transactional(readOnly = true)
    public List<RelationshipDto> listRelationships(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        return relRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, ctx.version().getId()).stream()
                .map(this::toRelDto)
                .toList();
    }

    @Transactional
    public RelationshipDto createRelationship(Long caseId, Long versionId, RelationshipCreateRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String from = req.fromCharCode().trim().toUpperCase(Locale.ROOT);
        String to = req.toCharCode().trim().toUpperCase(Locale.ROOT);
        if (from.equals(to)) {
            throw new IllegalArgumentException("Không thể tạo quan hệ giữa cùng một nhân vật.");
        }
        if (!charRepo.existsByCaseIdAndVersionIdAndCharCodeIgnoreCase(caseId, verId, from)
                || !charRepo.existsByCaseIdAndVersionIdAndCharCodeIgnoreCase(caseId, verId, to)) {
            throw new IllegalArgumentException("Mã nhân vật trong quan hệ không tồn tại ở phiên bản này.");
        }

        CaseRelationship rel = new CaseRelationship();
        rel.setCaseId(caseId);
        rel.setVersionId(verId);
        rel.setFromCharCode(from);
        rel.setToCharCode(to);
        rel.setRelationType(req.relationType().trim().toUpperCase(Locale.ROOT));
        rel.setPublicDescription(req.publicDescription().trim());
        rel = relRepo.save(rel);

        auditService.record(caseId, verId, "RELATIONSHIP_CREATED", "case_relationships",
                Map.of("from", from, "to", to, "type", rel.getRelationType()), false);
        return toRelDto(rel);
    }

    @Transactional
    public void deleteRelationship(Long caseId, Long relId) {
        CaseRelationship rel = relRepo.findById(relId)
                .filter(r -> r.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy quan hệ #" + relId));
        versionGuard.requireEditableVersion(caseId, rel.getVersionId());
        relRepo.delete(rel);
    }

    @Override
    @Transactional
    public void cloneVersionContent(Long caseId, Long sourceVersionId, Long targetVersionId) {
        for (CaseCharacter src : charRepo.findByCaseIdAndVersionIdOrderByCharCodeAsc(caseId, sourceVersionId)) {
            CaseCharacter copy = new CaseCharacter();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setCharCode(src.getCharCode());
            copy.setName(src.getName());
            copy.setRoleType(src.getRoleType());
            copy.setOccupation(src.getOccupation());
            copy.setPublicBio(src.getPublicBio());
            copy.setAlibiSummary(src.getAlibiSummary());
            copy.setAvatarUrl(src.getAvatarUrl());
            charRepo.save(copy);
        }
        for (CaseRelationship rel : relRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, sourceVersionId)) {
            CaseRelationship copy = new CaseRelationship();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setFromCharCode(rel.getFromCharCode());
            copy.setToCharCode(rel.getToCharCode());
            copy.setRelationType(rel.getRelationType());
            copy.setPublicDescription(rel.getPublicDescription());
            relRepo.save(copy);
        }
    }

    private void syncSuspectCount(DetectiveCase detectiveCase, Long versionId) {
        long suspects = charRepo.countByCaseIdAndVersionIdAndRoleType(
                detectiveCase.getId(), versionId, CaseCharacter.CharacterRoleType.SUSPECT);
        if (suspects > 0 && detectiveCase.getCurrentVersionId().equals(versionId)) {
            detectiveCase.setSuspectCount((int) suspects);
            caseRepo.save(detectiveCase);
        }
    }

    private void applyFields(CaseCharacter c, CharacterUpsertRequest req) {
        c.setName(req.name().trim());
        c.setRoleType(req.roleType());
        c.setOccupation(req.occupation() != null ? req.occupation().trim() : null);
        c.setPublicBio(req.publicBio().trim());
        c.setAlibiSummary(req.alibiSummary() != null ? req.alibiSummary().trim() : null);
        c.setAvatarUrl(req.avatarUrl() != null ? req.avatarUrl().trim() : null);
    }

    private String resolveCode(Long caseId, Long versionId, String requested) {
        if (requested != null && !requested.isBlank()) {
            String clean = requested.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
            if (clean.length() < 2) {
                throw new IllegalArgumentException("Mã nhân vật phải có ít nhất 2 ký tự.");
            }
            if (charRepo.existsByCaseIdAndVersionIdAndCharCodeIgnoreCase(caseId, versionId, clean)) {
                throw new IllegalArgumentException("Mã nhân vật '" + clean + "' đã tồn tại trong phiên bản này.");
            }
            return clean;
        }
        int seq = charRepo.findByCaseIdAndVersionIdOrderByCharCodeAsc(caseId, versionId).size() + 1;
        String candidate = String.format("CHAR-%02d", seq);
        while (charRepo.existsByCaseIdAndVersionIdAndCharCodeIgnoreCase(caseId, versionId, candidate)) {
            seq++;
            candidate = String.format("CHAR-%02d", seq);
        }
        return candidate;
    }

    private CharacterDto toDto(CaseCharacter c) {
        return new CharacterDto(c.getId(), c.getCaseId(), c.getVersionId(), c.getCharCode(),
                c.getName(), c.getRoleType(), c.getOccupation(), c.getPublicBio(),
                c.getAlibiSummary(), c.getAvatarUrl(), c.getCreatedAt());
    }

    private RelationshipDto toRelDto(CaseRelationship r) {
        return new RelationshipDto(r.getId(), r.getCaseId(), r.getVersionId(), r.getFromCharCode(),
                r.getToCharCode(), r.getRelationType(), r.getPublicDescription(), r.getCreatedAt());
    }
}
