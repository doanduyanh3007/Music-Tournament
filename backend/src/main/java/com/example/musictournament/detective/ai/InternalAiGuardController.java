package com.example.musictournament.detective.ai;

import com.example.musictournament.detective.simulation.PlaytestSimulationService;
import com.example.musictournament.detective.validation.ValidationOrchestratorService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/internal/ai")
@PreAuthorize("hasRole('INTERNAL_AI')")
public class InternalAiGuardController {

    private final LlmClient llmClient;
    private final AiSchemaValidatorService schemaValidator;
    private final ValidationOrchestratorService validationService;
    private final PlaytestSimulationService simulationService;

    public InternalAiGuardController(
            LlmClient llmClient,
            AiSchemaValidatorService schemaValidator,
            ValidationOrchestratorService validationService,
            PlaytestSimulationService simulationService
    ) {
        this.llmClient = llmClient;
        this.schemaValidator = schemaValidator;
        this.validationService = validationService;
        this.simulationService = simulationService;
    }

    @GetMapping("/health")
    public Map<String, Object> internalHealth() {
        return Map.of(
                "status", "ready",
                "module", "ckat-detective-ai-orchestrator",
                "providerMode", llmClient.getProviderMode(),
                "modelName", llmClient.getModelName(),
                "externalConfigured", llmClient.isExternalConfigured()
        );
    }

    @PostMapping("/research")
    public JsonNode internalResearch(@RequestBody(required = false) String contextJson) {
        String raw = llmClient.generateStructuredJson("RESEARCH_CONCEPT",
                "Generate detective research concept JSON", "Create research concept.", contextJson);
        return schemaValidator.parseAndValidate(raw, "research-concept.schema.json");
    }

    @PostMapping("/generate-story")
    public JsonNode internalGenerateStory(@RequestBody(required = false) String contextJson) {
        String raw = llmClient.generateStructuredJson("STORY_ARCHITECTURE",
                "Generate detective story architecture JSON", "Create story architecture.", contextJson);
        return schemaValidator.parseAndValidate(raw, "story-architecture.schema.json");
    }

    @PostMapping("/generate-evidence")
    public JsonNode internalGenerateEvidence(@RequestBody(required = false) String contextJson) {
        String raw = llmClient.generateStructuredJson("EVIDENCE_CONSTRUCTION",
                "Generate detective evidence JSON", "Create evidence and graph.", contextJson);
        return schemaValidator.parseAndValidate(raw, "evidence-construction.schema.json");
    }

    @PostMapping("/generate-gameplay")
    public JsonNode internalGenerateGameplay(@RequestBody(required = false) String contextJson) {
        String raw = llmClient.generateStructuredJson("GAMEPLAY_CONSTRUCTION",
                "Generate detective gameplay JSON", "Create chapters, questions and challenges.", contextJson);
        return schemaValidator.parseAndValidate(raw, "gameplay-construction.schema.json");
    }

    @PostMapping("/validate")
    public ValidationOrchestratorService.ValidationReportDto internalValidate(
            @RequestParam Long caseId,
            @RequestParam(required = false) Long versionId
    ) {
        return validationService.runFullValidation(caseId, versionId);
    }

    @PostMapping("/simulate")
    public PlaytestSimulationService.SimulationSummaryDto internalSimulate(
            @RequestParam Long caseId,
            @RequestParam(required = false) Long versionId
    ) {
        return simulationService.runAllPersonas(caseId, versionId);
    }

    @PostMapping("/revise")
    public ValidationOrchestratorService.ValidationReportDto internalReviseAndRevalidate(
            @RequestParam Long caseId,
            @RequestParam(required = false) Long versionId
    ) {
        return validationService.runFullValidation(caseId, versionId);
    }
}
