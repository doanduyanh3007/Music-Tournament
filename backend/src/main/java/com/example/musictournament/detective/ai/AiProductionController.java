package com.example.musictournament.detective.ai;

import com.example.musictournament.detective.ai.AiOrchestratorService.JobDto;
import com.example.musictournament.detective.ai.AiOrchestratorService.PipelineStatusDto;
import com.example.musictournament.detective.cases.CaseVersionGuardService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/detective/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class AiProductionController {

    private final AiOrchestratorService orchestratorService;
    private final CaseVersionGuardService versionGuard;

    public AiProductionController(AiOrchestratorService orchestratorService, CaseVersionGuardService versionGuard) {
        this.orchestratorService = orchestratorService;
        this.versionGuard = versionGuard;
    }

    @PostMapping("/cases/{id}/generate")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('ADMIN')")
    public PipelineStatusDto generateCase(
            @PathVariable Long id,
            @RequestParam(required = false) Long versionId,
            @RequestParam(name = "async", defaultValue = "false") boolean asyncMode
    ) {
        if (asyncMode) {
            var ctx = versionGuard.requireEditableVersion(id, versionId);
            orchestratorService.markPipelineQueued(id, ctx.version().getId());
            orchestratorService.runProductionPipelineAsync(id, ctx.version().getId());
            return orchestratorService.getCaseJobs(id);
        }
        return orchestratorService.runProductionPipelineSync(id, versionId);
    }

    @GetMapping("/cases/{id}/jobs")
    public PipelineStatusDto getCaseJobs(@PathVariable Long id) {
        return orchestratorService.getCaseJobs(id);
    }

    @GetMapping("/jobs/{id}")
    public JobDto getJob(@PathVariable Long id) {
        return orchestratorService.getJob(id);
    }
}
