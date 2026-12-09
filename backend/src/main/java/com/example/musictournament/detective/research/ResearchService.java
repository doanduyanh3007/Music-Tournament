package com.example.musictournament.detective.research;

import com.example.musictournament.detective.cases.CaseDtos.CaseSourceDto;
import com.example.musictournament.detective.cases.CaseDtos.CaseSourceInput;
import com.example.musictournament.detective.cases.CaseVersionGuardService;
import com.example.musictournament.detective.cases.ContentType;
import com.example.musictournament.detective.cases.DetectiveCase;
import com.example.musictournament.detective.cases.DetectiveCaseRepository;
import com.example.musictournament.detective.common.CaseAuditService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class ResearchService {

    private final DetectiveCaseRepository caseRepo;
    private final CaseSourceRepository sourceRepo;
    private final CaseVersionGuardService versionGuard;
    private final CaseAuditService auditService;

    public ResearchService(
            DetectiveCaseRepository caseRepo,
            CaseSourceRepository sourceRepo,
            CaseVersionGuardService versionGuard,
            CaseAuditService auditService
    ) {
        this.caseRepo = caseRepo;
        this.sourceRepo = sourceRepo;
        this.versionGuard = versionGuard;
        this.auditService = auditService;
    }

    public record ResearchOverviewDto(
            long totalCases,
            long originalCount,
            long historicalCount,
            double originalPercent,
            double historicalPercent,
            double targetOriginalPercent,
            double targetHistoricalPercent,
            ContentType recommendedNextType,
            long totalSourcesCount
    ) {}

    @Transactional(readOnly = true)
    public ResearchOverviewDto getOverview() {
        List<DetectiveCase> all = caseRepo.findAll();
        long total = all.size();
        long original = all.stream().filter(c -> c.getContentType() == ContentType.ORIGINAL_MYSTERY).count();
        long historical = all.stream().filter(c -> c.getContentType() == ContentType.HISTORICAL_INSPIRATION).count();

        double originalPct = total > 0 ? Math.round((original * 1000.0 / total)) / 10.0 : 0.0;
        double historicalPct = total > 0 ? Math.round((historical * 1000.0 / total)) / 10.0 : 0.0;

        ContentType recommended = (total > 0 && historicalPct < 30.0)
                ? ContentType.HISTORICAL_INSPIRATION
                : ContentType.ORIGINAL_MYSTERY;

        return new ResearchOverviewDto(
                total,
                original,
                historical,
                originalPct,
                historicalPct,
                70.0,
                30.0,
                recommended,
                sourceRepo.count()
        );
    }

    @Transactional(readOnly = true)
    public List<CaseSourceDto> listSources(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        return sourceRepo.findByCaseIdAndVersionIdOrderByCreatedAtAsc(caseId, ctx.version().getId())
                .stream().map(this::toDto).toList();
    }

    @Transactional
    public CaseSourceDto addSource(Long caseId, Long versionId, CaseSourceInput input) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();

        CaseSource src = new CaseSource();
        src.setCaseId(caseId);
        src.setVersionId(verId);
        src.setSourceTitle(input.sourceTitle().trim());
        src.setSourceUrl(input.sourceUrl().trim());
        src.setAuthorOrAgency(input.authorOrAgency().trim());
        src.setPublishedDate(input.publishedDate() != null ? input.publishedDate().trim() : null);
        src.setLicenseNote(input.licenseNote() != null ? input.licenseNote().trim() : null);
        src.setUsedInformationSummary(input.usedInformationSummary().trim());
        src = sourceRepo.save(src);

        auditService.record(caseId, verId, "SOURCE_ADDED", "case_sources",
                Map.of("title", src.getSourceTitle(), "agency", src.getAuthorOrAgency()), false);
        return toDto(src);
    }

    @Transactional
    public void deleteSource(Long caseId, Long sourceId) {
        CaseSource src = sourceRepo.findById(sourceId)
                .filter(s -> s.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nguồn tham khảo #" + sourceId));
        var ctx = versionGuard.requireEditableVersion(caseId, src.getVersionId());
        if (ctx.detectiveCase().getContentType() == ContentType.HISTORICAL_INSPIRATION
                && sourceRepo.findByCaseIdAndVersionIdOrderByCreatedAtAsc(caseId, src.getVersionId()).size() <= 1) {
            throw new IllegalStateException("Hồ sơ Historical Inspiration phải giữ ít nhất 1 nguồn tham khảo công khai.");
        }
        sourceRepo.delete(src);
    }

    private CaseSourceDto toDto(CaseSource s) {
        return new CaseSourceDto(
                s.getId(),
                s.getSourceTitle(),
                s.getSourceUrl(),
                s.getAuthorOrAgency(),
                s.getPublishedDate(),
                s.getLicenseNote(),
                s.getUsedInformationSummary(),
                s.getCreatedAt()
        );
    }
}
