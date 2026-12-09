package com.example.musictournament.detective.cases;

import com.example.musictournament.detective.sealed.SealedVaultService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class CaseDtos {

    private CaseDtos() {}

    public record CaseSourceInput(
            @NotBlank(message = "Tên nguồn tham khảo không được để trống") @Size(max = 255) String sourceTitle,
            @NotBlank(message = "URL nguồn tham khảo không được để trống") @Size(max = 500) String sourceUrl,
            @NotBlank(message = "Tác giả / Cơ quan phát hành không được để trống") @Size(max = 150) String authorOrAgency,
            @Size(max = 40) String publishedDate,
            @Size(max = 120) String licenseNote,
            @NotBlank(message = "Tóm tắt thông tin sử dụng không được để trống") String usedInformationSummary
    ) {}

    public record CreateCaseRequest(
            @Size(max = 40) String caseCode,
            @NotBlank(message = "Tiêu đề vụ án không được để trống") @Size(max = 200) String title,
            @NotBlank(message = "Mô tả công khai không được để trống") String publicDescription,
            @NotNull(message = "Loại nội dung không được để trống") ContentType contentType,
            @NotNull(message = "Độ khó không được để trống") CaseDifficulty difficulty,
            @Min(1) @Max(20) Integer chapterCount,
            @Min(1) @Max(20) Integer suspectCount,
            @Min(1) @Max(10) Integer endingCount,
            @Valid List<CaseSourceInput> sources
    ) {}

    public record UpdateCaseRequest(
            @NotBlank(message = "Tiêu đề vụ án không được để trống") @Size(max = 200) String title,
            @NotBlank(message = "Mô tả công khai không được để trống") String publicDescription,
            @NotNull ContentType contentType,
            @NotNull CaseDifficulty difficulty,
            @Min(1) @Max(20) Integer chapterCount,
            @Min(1) @Max(20) Integer suspectCount,
            @Min(1) @Max(10) Integer endingCount
    ) {}

    public record CreateVersionRequest(
            boolean majorUpdate,
            @Size(max = 60) String versionTag,
            @NotBlank(message = "Lý do tạo phiên bản mới không được để trống") @Size(max = 500) String changeReason,
            @Size(max = 500) String changeSummary
    ) {}

    public record CaseSourceDto(
            Long id,
            String sourceTitle,
            String sourceUrl,
            String authorOrAgency,
            String publishedDate,
            String licenseNote,
            String usedInformationSummary,
            Instant createdAt
    ) {}

    public record CaseVersionDto(
            Long id,
            Long caseId,
            String versionNumber,
            String versionTag,
            ProductionStatus status,
            String changeSummary,
            String changeReason,
            String validationSummary,
            String createdBy,
            boolean immutable,
            Instant createdAt
    ) {}

    public record AdminCaseSummaryDto(
            Long id,
            String caseCode,
            String title,
            String publicDescription,
            ContentType contentType,
            CaseDifficulty difficulty,
            int chapterCount,
            int suspectCount,
            int endingCount,
            String currentVersionNumber,
            Long currentVersionId,
            Long publishedVersionId,
            ProductionStatus productionStatus,
            ValidationStatus validationStatus,
            PublicationStatus publicationStatus,
            String createdBy,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record AdminCaseDetailDto(
            AdminCaseSummaryDto summary,
            SealedVaultService.SealedVaultSummary sealedStatus,
            List<CaseVersionDto> versions,
            List<CaseSourceDto> sources
    ) {}

    public record DashboardSummaryDto(
            long totalCases,
            long originalCount,
            long historicalCount,
            double originalRatioPercent,
            double historicalRatioPercent,
            Map<String, Long> difficultyCounts,
            long inProductionCount,
            long runningJobsCount,
            long failedCasesCount,
            long pendingReviewCount,
            long publishedCount
    ) {}

    public record PlayerCaseSummaryDto(
            Long id,
            String caseCode,
            String title,
            String publicDescription,
            ContentType contentType,
            CaseDifficulty difficulty,
            int chapterCount,
            int suspectCount,
            int endingCount,
            Long publishedVersionId,
            String versionNumber
    ) {}

    public record CaseAuditLogDto(
            Long id,
            Long caseId,
            Long versionId,
            String actor,
            String actorRole,
            String action,
            String targetResource,
            String detailJson,
            boolean sealedAccess,
            Instant createdAt
    ) {}
}
