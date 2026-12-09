package com.example.musictournament.detective.validation;

import com.example.musictournament.detective.validation.ValidationOrchestratorService.IssueDto;
import com.example.musictournament.detective.validation.ValidationOrchestratorService.ValidationReportDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/detective/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class ValidationController {

    private final ValidationOrchestratorService validationService;

    public ValidationController(ValidationOrchestratorService validationService) {
        this.validationService = validationService;
    }

    public record ResolveIssueRequest(@NotBlank(message = "Giải trình không được để trống") String resolutionNote) {}

    @GetMapping("/cases/{id}/validation")
    public ValidationReportDto getValidation(
            @PathVariable Long id,
            @RequestParam(required = false) Long versionId
    ) {
        return validationService.getLatestValidation(id, versionId);
    }

    @PostMapping("/cases/{id}/validate")
    @PreAuthorize("hasRole('ADMIN')")
    public ValidationReportDto runValidation(
            @PathVariable Long id,
            @RequestParam(required = false) Long versionId
    ) {
        return validationService.runFullValidation(id, versionId);
    }

    @PostMapping("/cases/{id}/validation/issues/{issueId}/resolve")
    @PreAuthorize("hasRole('ADMIN')")
    public IssueDto resolveIssue(
            @PathVariable Long id,
            @PathVariable Long issueId,
            @Valid @RequestBody ResolveIssueRequest req
    ) {
        return validationService.resolveIssue(id, issueId, req.resolutionNote());
    }
}
