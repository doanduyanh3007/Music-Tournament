package com.example.musictournament.detective.cases;

import com.example.musictournament.detective.cases.CaseDtos.*;
import com.example.musictournament.detective.common.CaseAuditLog;
import com.example.musictournament.detective.common.CaseAuditLogRepository;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.common.DetectivePrincipal;
import com.example.musictournament.detective.research.CaseSource;
import com.example.musictournament.detective.research.CaseSourceRepository;
import com.example.musictournament.detective.sealed.SealedVaultService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class CaseService {

    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionRepository versionRepo;
    private final CaseGenerationJobRepository jobRepo;
    private final CaseSourceRepository sourceRepo;
    private final CaseAuditLogRepository auditRepo;
    private final CaseAuditService auditService;
    private final SealedVaultService sealedVaultService;
    private final List<VersionContentCloner> contentCloners;

    public CaseService(
            DetectiveCaseRepository caseRepo,
            CaseVersionRepository versionRepo,
            CaseGenerationJobRepository jobRepo,
            CaseSourceRepository sourceRepo,
            CaseAuditLogRepository auditRepo,
            CaseAuditService auditService,
            SealedVaultService sealedVaultService,
            List<VersionContentCloner> contentCloners
    ) {
        this.caseRepo = caseRepo;
        this.versionRepo = versionRepo;
        this.jobRepo = jobRepo;
        this.sourceRepo = sourceRepo;
        this.auditRepo = auditRepo;
        this.auditService = auditService;
        this.sealedVaultService = sealedVaultService;
        this.contentCloners = contentCloners;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryDto getDashboardSummary() {
        List<DetectiveCase> all = caseRepo.findAll();
        long total = all.size();
        long original = all.stream().filter(c -> c.getContentType() == ContentType.ORIGINAL_MYSTERY).count();
        long historical = all.stream().filter(c -> c.getContentType() == ContentType.HISTORICAL_INSPIRATION).count();

        double originalRatio = total > 0 ? Math.round((original * 1000.0 / total)) / 10.0 : 0.0;
        double historicalRatio = total > 0 ? Math.round((historical * 1000.0 / total)) / 10.0 : 0.0;

        Map<String, Long> difficultyCounts = new LinkedHashMap<>();
        for (CaseDifficulty diff : CaseDifficulty.values()) {
            difficultyCounts.put(diff.name(), all.stream().filter(c -> c.getDifficulty() == diff).count());
        }

        long inProduction = all.stream().filter(c ->
                c.getProductionStatus() == ProductionStatus.DRAFT
                        || c.getProductionStatus() == ProductionStatus.GENERATING
                        || c.getProductionStatus() == ProductionStatus.VALIDATING
                        || c.getProductionStatus() == ProductionStatus.REVISING
        ).count();

        long runningJobs = jobRepo.countByStatusIn(List.of(JobStatus.PENDING, JobStatus.RUNNING, JobStatus.RETRYING));
        long failedCases = all.stream().filter(c ->
                c.getValidationStatus() == ValidationStatus.FAILED
                        || c.getValidationStatus() == ValidationStatus.BLOCKED
                        || c.getProductionStatus() == ProductionStatus.REJECTED
        ).count();
        long pendingReview = all.stream().filter(c -> c.getProductionStatus() == ProductionStatus.READY_FOR_REVIEW).count();
        long published = all.stream().filter(c -> c.getPublicationStatus() == PublicationStatus.PUBLISHED).count();

        return new DashboardSummaryDto(
                total,
                original,
                historical,
                originalRatio,
                historicalRatio,
                difficultyCounts,
                inProduction,
                runningJobs,
                failedCases,
                pendingReview,
                published
        );
    }

    @Transactional(readOnly = true)
    public List<AdminCaseSummaryDto> listAdminCases(
            ContentType contentType,
            CaseDifficulty difficulty,
            ProductionStatus productionStatus,
            String search
    ) {
        String q = search != null ? search.trim().toLowerCase(Locale.ROOT) : "";
        return caseRepo.findAllByOrderByUpdatedAtDesc().stream()
                .filter(c -> contentType == null || c.getContentType() == contentType)
                .filter(c -> difficulty == null || c.getDifficulty() == difficulty)
                .filter(c -> productionStatus == null || c.getProductionStatus() == productionStatus)
                .filter(c -> q.isEmpty()
                        || c.getTitle().toLowerCase(Locale.ROOT).contains(q)
                        || c.getCaseCode().toLowerCase(Locale.ROOT).contains(q))
                .map(this::toSummaryDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminCaseDetailDto getAdminCaseDetail(Long caseId) {
        DetectiveCase c = findCaseOrThrow(caseId);
        List<CaseVersionDto> versions = versionRepo.findByCaseIdOrderByCreatedAtDesc(caseId).stream()
                .map(this::toVersionDto)
                .toList();
        Long activeVerId = c.getCurrentVersionId();
        List<CaseSourceDto> sources = activeVerId != null
                ? sourceRepo.findByCaseIdAndVersionIdOrderByCreatedAtAsc(caseId, activeVerId).stream()
                .map(this::toSourceDto).toList()
                : List.of();
        SealedVaultService.SealedVaultSummary sealedSummary = activeVerId != null
                ? sealedVaultService.getNonSpoilerSummary(caseId, activeVerId)
                : new SealedVaultService.SealedVaultSummary(true, false, false, false, 0);

        return new AdminCaseDetailDto(toSummaryDto(c), sealedSummary, versions, sources);
    }

    @Transactional
    public AdminCaseDetailDto createCase(CreateCaseRequest req) {
        if (req.contentType() == ContentType.HISTORICAL_INSPIRATION
                && (req.sources() == null || req.sources().isEmpty())) {
            throw new IllegalArgumentException("Hồ sơ Historical Inspiration bắt buộc phải khai báo ít nhất 1 nguồn tham khảo công khai.");
        }

        String actor = currentUsername();
        String code = resolveUniqueCaseCode(req.caseCode());

        DetectiveCase entity = new DetectiveCase();
        entity.setCaseCode(code);
        entity.setTitle(req.title().trim());
        entity.setPublicDescription(req.publicDescription().trim());
        entity.setContentType(req.contentType());
        entity.setDifficulty(req.difficulty());
        entity.setChapterCount(req.chapterCount() != null ? req.chapterCount() : defaultChapters(req.difficulty()));
        entity.setSuspectCount(req.suspectCount() != null ? req.suspectCount() : defaultSuspects(req.difficulty()));
        entity.setEndingCount(req.endingCount() != null ? req.endingCount() : 2);
        entity.setCurrentVersionNumber("1.0");
        entity.setProductionStatus(ProductionStatus.DRAFT);
        entity.setValidationStatus(ValidationStatus.NOT_RUN);
        entity.setPublicationStatus(PublicationStatus.UNPUBLISHED);
        entity.setCreatedBy(actor);
        entity = caseRepo.save(entity);

        CaseVersion v1 = new CaseVersion();
        v1.setCaseId(entity.getId());
        v1.setVersionNumber("1.0");
        v1.setVersionTag("Initial Draft");
        v1.setStatus(ProductionStatus.DRAFT);
        v1.setChangeSummary("Khởi tạo hồ sơ vụ án");
        v1.setChangeReason("Tạo mới hồ sơ trong Case Studio");
        v1.setCreatedBy(actor);
        v1.setImmutable(false);
        v1 = versionRepo.save(v1);

        entity.setCurrentVersionId(v1.getId());
        entity = caseRepo.save(entity);

        if (req.sources() != null) {
            for (CaseSourceInput s : req.sources()) {
                CaseSource src = new CaseSource();
                src.setCaseId(entity.getId());
                src.setVersionId(v1.getId());
                src.setSourceTitle(s.sourceTitle().trim());
                src.setSourceUrl(s.sourceUrl().trim());
                src.setAuthorOrAgency(s.authorOrAgency().trim());
                src.setPublishedDate(s.publishedDate() != null ? s.publishedDate().trim() : null);
                src.setLicenseNote(s.licenseNote() != null ? s.licenseNote().trim() : null);
                src.setUsedInformationSummary(s.usedInformationSummary().trim());
                sourceRepo.save(src);
            }
        }

        auditService.record(entity.getId(), v1.getId(), "CASE_CREATED", "detective_cases",
                Map.of("caseCode", entity.getCaseCode(), "contentType", entity.getContentType().name(),
                        "difficulty", entity.getDifficulty().name()), false);

        return getAdminCaseDetail(entity.getId());
    }

    @Transactional
    public AdminCaseSummaryDto updateCase(Long caseId, UpdateCaseRequest req) {
        DetectiveCase entity = findCaseOrThrow(caseId);
        CaseVersion currentVersion = entity.getCurrentVersionId() != null
                ? versionRepo.findById(entity.getCurrentVersionId()).orElse(null)
                : null;

        if (entity.getProductionStatus() == ProductionStatus.PUBLISHED
                || (currentVersion != null && currentVersion.isImmutable())) {
            throw new IllegalStateException("Không thể sửa trực tiếp phiên bản đã phát hành/đã khóa. Hãy tạo phiên bản mới trước.");
        }

        entity.setTitle(req.title().trim());
        entity.setPublicDescription(req.publicDescription().trim());
        entity.setContentType(req.contentType());
        entity.setDifficulty(req.difficulty());
        if (req.chapterCount() != null) entity.setChapterCount(req.chapterCount());
        if (req.suspectCount() != null) entity.setSuspectCount(req.suspectCount());
        if (req.endingCount() != null) entity.setEndingCount(req.endingCount());
        entity = caseRepo.save(entity);

        auditService.record(entity.getId(), entity.getCurrentVersionId(), "CASE_UPDATED", "detective_cases",
                Map.of("version", entity.getCurrentVersionNumber()), false);

        return toSummaryDto(entity);
    }

    @Transactional
    public CaseVersionDto createNewVersion(Long caseId, CreateVersionRequest req) {
        DetectiveCase entity = findCaseOrThrow(caseId);
        String actor = currentUsername();

        Long previousVersionId = entity.getCurrentVersionId();
        if (previousVersionId != null) {
            versionRepo.findById(previousVersionId).ifPresent(prev -> {
                if (prev.getStatus() == ProductionStatus.PUBLISHED || prev.getStatus() == ProductionStatus.APPROVED) {
                    prev.setImmutable(true);
                    versionRepo.save(prev);
                }
            });
        }

        String nextNumber = computeNextVersion(entity.getCurrentVersionNumber(), req.majorUpdate());

        CaseVersion next = new CaseVersion();
        next.setCaseId(entity.getId());
        next.setVersionNumber(nextNumber);
        next.setVersionTag(req.versionTag() != null && !req.versionTag().isBlank()
                ? req.versionTag().trim()
                : (req.majorUpdate() ? "Major Update" : "Revision"));
        next.setStatus(ProductionStatus.DRAFT);
        next.setChangeReason(req.changeReason().trim());
        next.setChangeSummary(req.changeSummary() != null ? req.changeSummary().trim() : "Cập nhật phiên bản mới");
        next.setCreatedBy(actor);
        next.setImmutable(false);
        next = versionRepo.save(next);

        if (previousVersionId != null) {
            for (CaseSource src : sourceRepo.findByCaseIdAndVersionIdOrderByCreatedAtAsc(entity.getId(), previousVersionId)) {
                CaseSource copy = new CaseSource();
                copy.setCaseId(entity.getId());
                copy.setVersionId(next.getId());
                copy.setSourceTitle(src.getSourceTitle());
                copy.setSourceUrl(src.getSourceUrl());
                copy.setAuthorOrAgency(src.getAuthorOrAgency());
                copy.setPublishedDate(src.getPublishedDate());
                copy.setLicenseNote(src.getLicenseNote());
                copy.setUsedInformationSummary(src.getUsedInformationSummary());
                sourceRepo.save(copy);
            }
            for (VersionContentCloner cloner : contentCloners) {
                cloner.cloneVersionContent(entity.getId(), previousVersionId, next.getId());
            }
        }

        entity.setCurrentVersionId(next.getId());
        entity.setCurrentVersionNumber(nextNumber);
        entity.setProductionStatus(ProductionStatus.DRAFT);
        entity.setValidationStatus(ValidationStatus.NOT_RUN);
        caseRepo.save(entity);

        auditService.record(entity.getId(), next.getId(), "VERSION_CREATED", "case_versions",
                Map.of("versionNumber", nextNumber, "reason", next.getChangeReason()), false);

        return toVersionDto(next);
    }

    @Transactional(readOnly = true)
    public List<CaseVersionDto> getVersions(Long caseId) {
        findCaseOrThrow(caseId);
        return versionRepo.findByCaseIdOrderByCreatedAtDesc(caseId).stream()
                .map(this::toVersionDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CaseAuditLogDto> getAuditLogs(Long caseId) {
        findCaseOrThrow(caseId);
        return auditRepo.findByCaseIdOrderByCreatedAtDesc(caseId).stream()
                .map(a -> new CaseAuditLogDto(
                        a.getId(),
                        a.getCaseId(),
                        a.getVersionId(),
                        a.getActor(),
                        a.getActorRole(),
                        a.getAction(),
                        a.getTargetResource(),
                        a.getDetailJson(),
                        a.isSealedAccess(),
                        a.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PlayerCaseSummaryDto> listPublishedCasesForPlayers() {
        return caseRepo.findByPublicationStatusOrderByUpdatedAtDesc(PublicationStatus.PUBLISHED).stream()
                .filter(c -> c.getPublishedVersionId() != null)
                .map(this::toPlayerSummaryDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public PlayerCaseSummaryDto getPublishedCaseForPlayers(Long caseId) {
        DetectiveCase c = findCaseOrThrow(caseId);
        if (c.getPublicationStatus() != PublicationStatus.PUBLISHED || c.getPublishedVersionId() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vụ án chưa được phát hành.");
        }
        return toPlayerSummaryDto(c);
    }

    private DetectiveCase findCaseOrThrow(Long caseId) {
        return caseRepo.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ vụ án #" + caseId));
    }

    private String resolveUniqueCaseCode(String requested) {
        if (requested != null && !requested.isBlank()) {
            String clean = requested.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
            if (clean.length() < 3) {
                throw new IllegalArgumentException("Case Code phải có ít nhất 3 ký tự chữ/số.");
            }
            if (caseRepo.existsByCaseCodeIgnoreCase(clean)) {
                throw new IllegalArgumentException("Case Code '" + clean + "' đã tồn tại.");
            }
            return clean;
        }
        long seq = caseRepo.count() + 1;
        String candidate = String.format("CKAT-%04d", seq);
        while (caseRepo.existsByCaseCodeIgnoreCase(candidate)) {
            seq++;
            candidate = String.format("CKAT-%04d", seq);
        }
        return candidate;
    }

    private String computeNextVersion(String current, boolean major) {
        String[] parts = (current != null ? current : "1.0").split("\\.");
        int maj = 1;
        int min = 0;
        try {
            if (parts.length >= 1) maj = Integer.parseInt(parts[0]);
            if (parts.length >= 2) min = Integer.parseInt(parts[1]);
        } catch (NumberFormatException ignored) {}
        return major ? (maj + 1) + ".0" : maj + "." + (min + 1);
    }

    private int defaultChapters(CaseDifficulty difficulty) {
        return switch (difficulty) {
            case EASY -> 1;
            case NORMAL -> 2;
            case HARD -> 3;
            case EXPERT -> 4;
        };
    }

    private int defaultSuspects(CaseDifficulty difficulty) {
        return switch (difficulty) {
            case EASY -> 3;
            case NORMAL -> 4;
            case HARD -> 5;
            case EXPERT -> 6;
        };
    }

    private String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof DetectivePrincipal p) {
            return p.username();
        }
        return auth != null ? auth.getName() : "system";
    }

    private AdminCaseSummaryDto toSummaryDto(DetectiveCase c) {
        return new AdminCaseSummaryDto(
                c.getId(),
                c.getCaseCode(),
                c.getTitle(),
                c.getPublicDescription(),
                c.getContentType(),
                c.getDifficulty(),
                c.getChapterCount(),
                c.getSuspectCount(),
                c.getEndingCount(),
                c.getCurrentVersionNumber(),
                c.getCurrentVersionId(),
                c.getPublishedVersionId(),
                c.getProductionStatus(),
                c.getValidationStatus(),
                c.getPublicationStatus(),
                c.getCreatedBy(),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }

    private CaseVersionDto toVersionDto(CaseVersion v) {
        return new CaseVersionDto(
                v.getId(),
                v.getCaseId(),
                v.getVersionNumber(),
                v.getVersionTag(),
                v.getStatus(),
                v.getChangeSummary(),
                v.getChangeReason(),
                v.getValidationSummary(),
                v.getCreatedBy(),
                v.isImmutable(),
                v.getCreatedAt()
        );
    }

    private CaseSourceDto toSourceDto(CaseSource s) {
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

    private PlayerCaseSummaryDto toPlayerSummaryDto(DetectiveCase c) {
        String verNum = versionRepo.findById(c.getPublishedVersionId())
                .map(CaseVersion::getVersionNumber)
                .orElse(c.getCurrentVersionNumber());
        return new PlayerCaseSummaryDto(
                c.getId(),
                c.getCaseCode(),
                c.getTitle(),
                c.getPublicDescription(),
                c.getContentType(),
                c.getDifficulty(),
                c.getChapterCount(),
                c.getSuspectCount(),
                c.getEndingCount(),
                c.getPublishedVersionId(),
                verNum
        );
    }
}
