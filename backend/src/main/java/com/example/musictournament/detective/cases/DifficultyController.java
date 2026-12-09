package com.example.musictournament.detective.cases;

import com.example.musictournament.detective.cases.DifficultyEngineService.*;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class DifficultyController {

    private final DifficultyEngineService difficultyEngine;

    public DifficultyController(DifficultyEngineService difficultyEngine) {
        this.difficultyEngine = difficultyEngine;
    }

    @GetMapping("/difficulty/config")
    public List<DifficultyConfigDto> listConfigs() {
        return difficultyEngine.listConfigs();
    }

    @PutMapping("/difficulty/config/{difficulty}")
    @PreAuthorize("hasRole('ADMIN')")
    public DifficultyConfigDto updateConfig(
            @PathVariable CaseDifficulty difficulty,
            @Valid @RequestBody DifficultyConfigUpdateRequest req
    ) {
        return difficultyEngine.updateConfig(difficulty, req);
    }

    @PostMapping("/cases/{caseId}/difficulty/evaluate")
    @PreAuthorize("hasRole('ADMIN')")
    public DifficultyAssessmentDto evaluateCase(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @RequestParam(defaultValue = "true") boolean apply
    ) {
        return difficultyEngine.evaluateCaseDifficulty(caseId, versionId, apply);
    }
}
