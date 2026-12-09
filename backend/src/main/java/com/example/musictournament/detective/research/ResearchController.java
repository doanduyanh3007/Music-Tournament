package com.example.musictournament.detective.research;

import com.example.musictournament.detective.cases.CaseDtos.CaseSourceDto;
import com.example.musictournament.detective.cases.CaseDtos.CaseSourceInput;
import com.example.musictournament.detective.research.ResearchService.ResearchOverviewDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class ResearchController {

    private final ResearchService researchService;

    public ResearchController(ResearchService researchService) {
        this.researchService = researchService;
    }

    @GetMapping("/research/overview")
    public ResearchOverviewDto overview() {
        return researchService.getOverview();
    }

    @GetMapping("/cases/{caseId}/sources")
    public List<CaseSourceDto> listSources(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId
    ) {
        return researchService.listSources(caseId, versionId);
    }

    @PostMapping("/cases/{caseId}/sources")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public CaseSourceDto addSource(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody CaseSourceInput input
    ) {
        return researchService.addSource(caseId, versionId, input);
    }

    @DeleteMapping("/cases/{caseId}/sources/{sourceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteSource(@PathVariable Long caseId, @PathVariable Long sourceId) {
        researchService.deleteSource(caseId, sourceId);
    }
}
