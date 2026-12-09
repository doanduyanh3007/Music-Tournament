package com.example.musictournament.detective.release;

import com.example.musictournament.detective.cases.CaseDtos.AdminCaseSummaryDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class ReleaseController {

    private final ReleaseManagerService releaseService;

    public ReleaseController(ReleaseManagerService releaseService) {
        this.releaseService = releaseService;
    }

    public record RollbackRequest(
            @NotNull Long targetVersionId,
            @NotBlank(message = "Lý do rollback không được để trống") String reason
    ) {}

    public record ArchiveRequest(String reason) {}

    @GetMapping("/releases")
    public List<AdminCaseSummaryDto> listReleases() {
        return releaseService.listReleaseCandidates();
    }

    @PostMapping("/cases/{id}/publish")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminCaseSummaryDto publishCase(@PathVariable Long id) {
        return releaseService.publishCase(id);
    }

    @PostMapping("/cases/{id}/rollback")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminCaseSummaryDto rollbackCase(
            @PathVariable Long id,
            @Valid @RequestBody RollbackRequest req
    ) {
        return releaseService.rollbackPublishedVersion(id, req.targetVersionId(), req.reason());
    }

    @PostMapping("/cases/{id}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminCaseSummaryDto archiveCase(
            @PathVariable Long id,
            @RequestBody(required = false) ArchiveRequest req
    ) {
        return releaseService.archiveCase(id, req != null ? req.reason() : null);
    }
}
