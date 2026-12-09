package com.example.musictournament.detective.sealed;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/detective/sealed")
@PreAuthorize("hasRole('CUSTODIAN')")
public class SealedVaultController {

    private final SealedVaultService vaultService;

    public SealedVaultController(SealedVaultService vaultService) {
        this.vaultService = vaultService;
    }

    public record SealPayloadRequest(
            @NotNull Long versionId,
            String solutionJson,
            String masterTimelineJson,
            String evidenceAnswersJson,
            String endingCode,
            String endingRuleJson
    ) {}

    @GetMapping("/cases/{caseId}/versions/{versionId}")
    public SealedVaultService.SealedBundleResponse readBundle(
            @PathVariable Long caseId,
            @PathVariable Long versionId
    ) {
        return vaultService.readSealedBundleForCustodian(caseId, versionId);
    }

    @PostMapping("/cases/{caseId}/seal")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> sealData(
            @PathVariable Long caseId,
            @Valid @RequestBody SealPayloadRequest req
    ) {
        if (req.solutionJson() != null && !req.solutionJson().isBlank()) {
            vaultService.storeSolution(caseId, req.versionId(), req.solutionJson());
        }
        if (req.masterTimelineJson() != null && !req.masterTimelineJson().isBlank()) {
            vaultService.storeTimeline(caseId, req.versionId(), req.masterTimelineJson());
        }
        if (req.evidenceAnswersJson() != null && !req.evidenceAnswersJson().isBlank()) {
            vaultService.storeEvidenceAnswers(caseId, req.versionId(), req.evidenceAnswersJson());
        }
        if (req.endingCode() != null && !req.endingCode().isBlank()
                && req.endingRuleJson() != null && !req.endingRuleJson().isBlank()) {
            vaultService.storeEndingCondition(caseId, req.versionId(), req.endingCode(), req.endingRuleJson());
        }
        return Map.of(
                "sealed", true,
                "caseId", caseId,
                "versionId", req.versionId(),
                "summary", vaultService.getNonSpoilerSummary(caseId, req.versionId())
        );
    }
}
