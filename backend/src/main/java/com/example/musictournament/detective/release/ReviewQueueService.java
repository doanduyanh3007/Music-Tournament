package com.example.musictournament.detective.release;

import com.example.musictournament.detective.cases.*;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.common.DetectivePrincipal;
import com.example.musictournament.detective.evidence.CaseDocument;
import com.example.musictournament.detective.evidence.CaseDocumentRepository;
import com.example.musictournament.detective.release.CaseReview.ReviewDecision;
import com.example.musictournament.detective.validation.ValidationOrchestratorService;
import com.example.musictournament.detective.validation.ValidationOrchestratorService.ValidationReportDto;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class ReviewQueueService {

    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionRepository versionRepo;
    private final CaseReviewRepository reviewRepo;
    private final CaseDocumentRepository docRepo;
    private final CaseVersionGuardService versionGuard;
    private final ValidationOrchestratorService validationService;
    private final CaseAuditService auditService;

    public ReviewQueueService(
            DetectiveCaseRepository caseRepo,
            CaseVersionRepository versionRepo,
            CaseReviewRepository reviewRepo,
            CaseDocumentRepository docRepo,
            CaseVersionGuardService versionGuard,
            ValidationOrchestratorService validationService,
            CaseAuditService auditService
    ) {
        this.caseRepo = caseRepo;
        this.versionRepo = versionRepo;
        this.reviewRepo = reviewRepo;
        this.docRepo = docRepo;
        this.versionGuard = versionGuard;
        this.validationService = validationService;
        this.auditService = auditService;
    }

    public record PublicDocumentPreviewDto(
            String docCode,
            CaseDocument.DocumentType docType,
            String title,
            String contentBody
    ) {}

    public record ReviewRecordDto(
            Long id,
            Long versionId,
            String reviewerUsername,
            ReviewDecision decision,
            String comment,
            Instant createdAt
    ) {}

    public record ReviewQueueItemDto(
            Long caseId,
            String caseCode,
            String title,
            String nonSpoilerDescription,
            CaseDifficulty difficulty,
            int chapterCount,
            int suspectCount,
            String versionNumber,
            Long versionId,
            ProductionStatus productionStatus,
            ValidationStatus validationStatus,
            ValidationReportDto validationReport,
            List<PublicDocumentPreviewDto> publicDocuments,
            List<ReviewRecordDto> reviewHistory
    ) {}

    @Transactional
    public ReviewQueueItemDto submitForReview(Long caseId, Long versionId) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        DetectiveCase dc = ctx.detectiveCase();
        CaseVersion version = ctx.version();
        Long verId = version.getId();

        ValidationReportDto report = validationService.getLatestValidation(caseId, verId);
        if (report.runId() == null || !report.readyForReview()) {
            throw new IllegalStateException("Chưa đạt điều kiện vào Review Queue: phải đạt Structural + Security Validation, 0 lỗi CRITICAL/HIGH chưa xử lý và hoàn tất Playtest Simulation.");
        }

        dc.setProductionStatus(ProductionStatus.READY_FOR_REVIEW);
        caseRepo.save(dc);
        version.setStatus(ProductionStatus.READY_FOR_REVIEW);
        versionRepo.save(version);

        auditService.record(caseId, verId, "SUBMITTED_FOR_REVIEW", "detective_cases",
                Map.of("validationRunId", report.runId()), false);

        return buildReviewQueueItem(dc, version);
    }

    @Transactional(readOnly = true)
    public List<ReviewQueueItemDto> listReviewQueue() {
        return caseRepo.findAllByOrderByUpdatedAtDesc().stream()
                .filter(c -> c.getProductionStatus() == ProductionStatus.READY_FOR_REVIEW
                        || c.getProductionStatus() == ProductionStatus.REVISING
                        || c.getProductionStatus() == ProductionStatus.APPROVED)
                .map(c -> {
                    CaseVersion v = c.getCurrentVersionId() != null
                            ? versionRepo.findById(c.getCurrentVersionId()).orElse(null)
                            : null;
                    return v != null ? buildReviewQueueItem(c, v) : null;
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Transactional
    public ReviewQueueItemDto approveCase(Long caseId, String comment) {
        DetectiveCase dc = findCaseOrThrow(caseId);
        if (dc.getProductionStatus() != ProductionStatus.READY_FOR_REVIEW) {
            throw new IllegalStateException("Chỉ có thể APPROVE hồ sơ đang ở trạng thái READY_FOR_REVIEW.");
        }
        CaseVersion version = versionRepo.findById(dc.getCurrentVersionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản hiện hành."));

        ValidationReportDto report = validationService.getLatestValidation(caseId, version.getId());
        if (!report.readyForReview()) {
            throw new IllegalStateException("Hồ sơ không còn đạt cổng kiểm định chất lượng.");
        }

        recordReview(caseId, version.getId(), ReviewDecision.APPROVE,
                comment != null && !comment.isBlank() ? comment.trim() : "Đạt chuẩn duyệt thủ công.");

        dc.setProductionStatus(ProductionStatus.APPROVED);
        caseRepo.save(dc);
        version.setStatus(ProductionStatus.APPROVED);
        version.setImmutable(true);
        versionRepo.save(version);

        auditService.record(caseId, version.getId(), "CASE_APPROVED", "case_reviews",
                Map.of("versionNumber", version.getVersionNumber()), false);

        return buildReviewQueueItem(dc, version);
    }

    @Transactional
    public ReviewQueueItemDto requestRevision(Long caseId, String comment) {
        if (comment == null || comment.isBlank()) {
            throw new IllegalArgumentException("Yêu cầu chỉnh sửa (REQUEST_REVISION) phải có lý do cụ thể.");
        }
        DetectiveCase dc = findCaseOrThrow(caseId);
        CaseVersion version = versionRepo.findById(dc.getCurrentVersionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản hiện hành."));

        recordReview(caseId, version.getId(), ReviewDecision.REQUEST_REVISION, comment.trim());

        dc.setProductionStatus(ProductionStatus.REVISING);
        caseRepo.save(dc);
        version.setStatus(ProductionStatus.REVISING);
        version.setImmutable(false);
        versionRepo.save(version);

        auditService.record(caseId, version.getId(), "CASE_REVISION_REQUESTED", "case_reviews",
                Map.of("comment", comment.trim()), false);

        return buildReviewQueueItem(dc, version);
    }

    @Transactional
    public ReviewQueueItemDto rejectCase(Long caseId, String comment) {
        if (comment == null || comment.isBlank()) {
            throw new IllegalArgumentException("Từ chối hồ sơ (REJECT) phải ghi rõ lý do.");
        }
        DetectiveCase dc = findCaseOrThrow(caseId);
        CaseVersion version = versionRepo.findById(dc.getCurrentVersionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản hiện hành."));

        recordReview(caseId, version.getId(), ReviewDecision.REJECT, comment.trim());

        dc.setProductionStatus(ProductionStatus.REJECTED);
        caseRepo.save(dc);
        version.setStatus(ProductionStatus.REJECTED);
        versionRepo.save(version);

        auditService.record(caseId, version.getId(), "CASE_REJECTED", "case_reviews",
                Map.of("comment", comment.trim()), false);

        return buildReviewQueueItem(dc, version);
    }

    private ReviewQueueItemDto buildReviewQueueItem(DetectiveCase dc, CaseVersion version) {
        Long verId = version.getId();
        ValidationReportDto report = validationService.getLatestValidation(dc.getId(), verId);
        List<PublicDocumentPreviewDto> publicDocs = docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(dc.getId(), verId)
                .stream()
                .filter(CaseDocument::isPublicVisible)
                .map(d -> new PublicDocumentPreviewDto(d.getDocCode(), d.getDocType(), d.getTitle(), d.getContentBody()))
                .toList();
        List<ReviewRecordDto> reviews = reviewRepo.findByCaseIdOrderByCreatedAtDesc(dc.getId()).stream()
                .map(r -> new ReviewRecordDto(r.getId(), r.getVersionId(), r.getReviewerUsername(), r.getDecision(), r.getComment(), r.getCreatedAt()))
                .toList();

        return new ReviewQueueItemDto(
                dc.getId(),
                dc.getCaseCode(),
                dc.getTitle(),
                dc.getPublicDescription(),
                dc.getDifficulty(),
                dc.getChapterCount(),
                dc.getSuspectCount(),
                version.getVersionNumber(),
                verId,
                dc.getProductionStatus(),
                dc.getValidationStatus(),
                report,
                publicDocs,
                reviews
        );
    }

    private void recordReview(Long caseId, Long versionId, ReviewDecision decision, String comment) {
        CaseReview r = new CaseReview();
        r.setCaseId(caseId);
        r.setVersionId(versionId);
        r.setReviewerUsername(currentUsername());
        r.setDecision(decision);
        r.setComment(comment);
        reviewRepo.save(r);
    }

    private DetectiveCase findCaseOrThrow(Long caseId) {
        return caseRepo.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ #" + caseId));
    }

    private String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof DetectivePrincipal p) {
            return p.username();
        }
        return auth != null ? auth.getName() : "reviewer";
    }
}
