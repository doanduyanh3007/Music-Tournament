package com.example.musictournament.detective.release;

import com.example.musictournament.detective.cases.*;
import com.example.musictournament.detective.cases.CaseDtos.AdminCaseSummaryDto;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.validation.ValidationOrchestratorService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class ReleaseManagerService {

    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionRepository versionRepo;
    private final ValidationOrchestratorService validationService;
    private final CaseAuditService auditService;

    public ReleaseManagerService(
            DetectiveCaseRepository caseRepo,
            CaseVersionRepository versionRepo,
            ValidationOrchestratorService validationService,
            CaseAuditService auditService
    ) {
        this.caseRepo = caseRepo;
        this.versionRepo = versionRepo;
        this.validationService = validationService;
        this.auditService = auditService;
    }

    @Transactional
    public AdminCaseSummaryDto publishCase(Long caseId) {
        DetectiveCase dc = findCaseOrThrow(caseId);
        if (dc.getProductionStatus() != ProductionStatus.APPROVED) {
            throw new IllegalStateException("Chỉ có thể phát hành hồ sơ đã được duyệt thủ công (APPROVED). Trạng thái hiện tại: " + dc.getProductionStatus());
        }
        CaseVersion currentVer = versionRepo.findById(dc.getCurrentVersionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản hiện hành."));

        var report = validationService.getLatestValidation(caseId, currentVer.getId());
        if (!report.readyForReview() || report.criticalCount() > 0 || report.highCount() > 0) {
            throw new IllegalStateException("Không thể phát hành: hồ sơ còn lỗi CRITICAL/HIGH hoặc chưa đạt Quality Gate.");
        }

        currentVer.setStatus(ProductionStatus.PUBLISHED);
        currentVer.setImmutable(true);
        versionRepo.save(currentVer);

        dc.setProductionStatus(ProductionStatus.PUBLISHED);
        dc.setPublicationStatus(PublicationStatus.PUBLISHED);
        dc.setPublishedVersionId(currentVer.getId());
        dc = caseRepo.save(dc);

        auditService.record(caseId, currentVer.getId(), "CASE_PUBLISHED", "detective_cases",
                Map.of("versionNumber", currentVer.getVersionNumber()), false);

        return toSummaryDto(dc);
    }

    @Transactional
    public AdminCaseSummaryDto rollbackPublishedVersion(Long caseId, Long targetVersionId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Phải ghi rõ lý do rollback phiên bản.");
        }
        DetectiveCase dc = findCaseOrThrow(caseId);
        CaseVersion target = versionRepo.findById(targetVersionId)
                .filter(v -> v.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản #" + targetVersionId));

        if (target.getStatus() != ProductionStatus.PUBLISHED && target.getStatus() != ProductionStatus.APPROVED) {
            throw new IllegalStateException("Chỉ có thể rollback về phiên bản đã từng APPROVED hoặc PUBLISHED.");
        }

        target.setStatus(ProductionStatus.PUBLISHED);
        target.setImmutable(true);
        versionRepo.save(target);

        dc.setPublishedVersionId(target.getId());
        dc.setPublicationStatus(PublicationStatus.PUBLISHED);
        dc = caseRepo.save(dc);

        auditService.record(caseId, target.getId(), "CASE_VERSION_ROLLBACK", "detective_cases",
                Map.of("rolledBackToVersion", target.getVersionNumber(), "reason", reason.trim()), false);

        return toSummaryDto(dc);
    }

    @Transactional
    public AdminCaseSummaryDto archiveCase(Long caseId, String reason) {
        DetectiveCase dc = findCaseOrThrow(caseId);
        dc.setPublicationStatus(PublicationStatus.ARCHIVED);
        dc = caseRepo.save(dc);

        auditService.record(caseId, dc.getPublishedVersionId(), "CASE_ARCHIVED", "detective_cases",
                Map.of("reason", reason != null ? reason.trim() : "Archived by admin"), false);
        return toSummaryDto(dc);
    }

    @Transactional(readOnly = true)
    public List<AdminCaseSummaryDto> listReleaseCandidates() {
        return caseRepo.findAllByOrderByUpdatedAtDesc().stream()
                .filter(c -> c.getProductionStatus() == ProductionStatus.APPROVED
                        || c.getProductionStatus() == ProductionStatus.PUBLISHED
                        || c.getPublicationStatus() == PublicationStatus.PUBLISHED
                        || c.getPublicationStatus() == PublicationStatus.ARCHIVED)
                .map(this::toSummaryDto)
                .toList();
    }

    private DetectiveCase findCaseOrThrow(Long caseId) {
        return caseRepo.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ #" + caseId));
    }

    private AdminCaseSummaryDto toSummaryDto(DetectiveCase c) {
        return new AdminCaseSummaryDto(
                c.getId(), c.getCaseCode(), c.getTitle(), c.getPublicDescription(),
                c.getContentType(), c.getDifficulty(), c.getChapterCount(), c.getSuspectCount(), c.getEndingCount(),
                c.getCurrentVersionNumber(), c.getCurrentVersionId(), c.getPublishedVersionId(),
                c.getProductionStatus(), c.getValidationStatus(), c.getPublicationStatus(),
                c.getCreatedBy(), c.getCreatedAt(), c.getUpdatedAt()
        );
    }
}
