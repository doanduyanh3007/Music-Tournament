package com.example.musictournament.detective.cases;

import com.example.musictournament.detective.cases.CaseDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class CaseAdminController {

    private final CaseService caseService;

    public CaseAdminController(CaseService caseService) {
        this.caseService = caseService;
    }

    @GetMapping("/dashboard")
    public DashboardSummaryDto dashboard() {
        return caseService.getDashboardSummary();
    }

    @GetMapping("/cases")
    public List<AdminCaseSummaryDto> listCases(
            @RequestParam(required = false) ContentType contentType,
            @RequestParam(required = false) CaseDifficulty difficulty,
            @RequestParam(required = false) ProductionStatus productionStatus,
            @RequestParam(required = false) String search
    ) {
        return caseService.listAdminCases(contentType, difficulty, productionStatus, search);
    }

    @PostMapping("/cases")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public AdminCaseDetailDto createCase(@Valid @RequestBody CreateCaseRequest request) {
        return caseService.createCase(request);
    }

    @GetMapping("/cases/{id}")
    public AdminCaseDetailDto getCase(@PathVariable Long id) {
        return caseService.getAdminCaseDetail(id);
    }

    @PutMapping("/cases/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminCaseSummaryDto updateCase(@PathVariable Long id, @Valid @RequestBody UpdateCaseRequest request) {
        return caseService.updateCase(id, request);
    }

    @GetMapping("/cases/{id}/versions")
    public List<CaseVersionDto> getVersions(@PathVariable Long id) {
        return caseService.getVersions(id);
    }

    @PostMapping("/cases/{id}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public CaseVersionDto createVersion(@PathVariable Long id, @Valid @RequestBody CreateVersionRequest request) {
        return caseService.createNewVersion(id, request);
    }

    @GetMapping("/cases/{id}/audit-logs")
    public List<CaseAuditLogDto> getAuditLogs(@PathVariable Long id) {
        return caseService.getAuditLogs(id);
    }
}
