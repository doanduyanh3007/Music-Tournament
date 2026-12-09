package com.example.musictournament.detective.story;

import com.example.musictournament.detective.story.StoryService.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin/cases/{caseId}/hypotheses")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class StoryController {

    private final StoryService storyService;

    public StoryController(StoryService storyService) {
        this.storyService = storyService;
    }

    @GetMapping
    public List<HypothesisDto> listHypotheses(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId
    ) {
        return storyService.listHypotheses(caseId, versionId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public HypothesisDto createHypothesis(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody HypothesisUpsertRequest req
    ) {
        return storyService.createHypothesis(caseId, versionId, req);
    }

    @PutMapping("/{hypothesisId}")
    @PreAuthorize("hasRole('ADMIN')")
    public HypothesisDto updateHypothesis(
            @PathVariable Long caseId,
            @PathVariable Long hypothesisId,
            @Valid @RequestBody HypothesisUpsertRequest req
    ) {
        return storyService.updateHypothesis(caseId, hypothesisId, req);
    }

    @DeleteMapping("/{hypothesisId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteHypothesis(@PathVariable Long caseId, @PathVariable Long hypothesisId) {
        storyService.deleteHypothesis(caseId, hypothesisId);
    }
}
