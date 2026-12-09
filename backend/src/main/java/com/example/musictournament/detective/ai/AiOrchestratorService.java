package com.example.musictournament.detective.ai;

import com.example.musictournament.detective.cases.*;
import com.example.musictournament.detective.character.CaseCharacter;
import com.example.musictournament.detective.character.CharacterService;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.common.DetectiveProperties;
import com.example.musictournament.detective.evidence.CaseDocument;
import com.example.musictournament.detective.evidence.CaseEvidence;
import com.example.musictournament.detective.evidence.EvidenceRelation;
import com.example.musictournament.detective.evidence.EvidenceService;
import com.example.musictournament.detective.gameplay.CaseChallenge;
import com.example.musictournament.detective.gameplay.CaseEnding;
import com.example.musictournament.detective.gameplay.CaseQuestion;
import com.example.musictournament.detective.gameplay.GameplayService;
import com.example.musictournament.detective.sealed.SealedVaultService;
import com.example.musictournament.detective.story.StoryService;
import com.example.musictournament.detective.timeline.TimelineService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

@Service
public class AiOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(AiOrchestratorService.class);

    public static final List<String> PRODUCTION_STAGES = List.of(
            "RESEARCH_CONCEPT",
            "CHARACTER_CONSTRUCTION",
            "STORY_ARCHITECTURE",
            "MASTER_TIMELINE_CONSTRUCTION",
            "EVIDENCE_CONSTRUCTION",
            "GAMEPLAY_CONSTRUCTION",
            "ENDING_CONSTRUCTION",
            "DIFFICULTY_ASSESSMENT"
    );

    private final LlmClient llmClient;
    private final AiSchemaValidatorService schemaValidator;
    private final DetectiveCaseRepository caseRepo;
    private final CaseGenerationJobRepository jobRepo;
    private final CaseVersionGuardService versionGuard;
    private final CharacterService characterService;
    private final StoryService storyService;
    private final TimelineService timelineService;
    private final EvidenceService evidenceService;
    private final GameplayService gameplayService;
    private final SealedVaultService sealedVaultService;
    private final DifficultyEngineService difficultyEngine;
    private final CaseAuditService auditService;
    private final DetectiveProperties properties;
    private final ObjectMapper objectMapper;

    public AiOrchestratorService(
            LlmClient llmClient,
            AiSchemaValidatorService schemaValidator,
            DetectiveCaseRepository caseRepo,
            CaseGenerationJobRepository jobRepo,
            CaseVersionGuardService versionGuard,
            CharacterService characterService,
            StoryService storyService,
            TimelineService timelineService,
            EvidenceService evidenceService,
            GameplayService gameplayService,
            SealedVaultService sealedVaultService,
            DifficultyEngineService difficultyEngine,
            CaseAuditService auditService,
            DetectiveProperties properties,
            ObjectMapper objectMapper
    ) {
        this.llmClient = llmClient;
        this.schemaValidator = schemaValidator;
        this.caseRepo = caseRepo;
        this.jobRepo = jobRepo;
        this.versionGuard = versionGuard;
        this.characterService = characterService;
        this.storyService = storyService;
        this.timelineService = timelineService;
        this.evidenceService = evidenceService;
        this.gameplayService = gameplayService;
        this.sealedVaultService = sealedVaultService;
        this.difficultyEngine = difficultyEngine;
        this.auditService = auditService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public record JobDto(
            Long id,
            Long caseId,
            Long versionId,
            String pipelineStage,
            JobStatus status,
            int retryCount,
            int maxRetries,
            String outputSummaryJson,
            String errorMessage,
            Instant createdAt,
            Instant startedAt,
            Instant finishedAt
    ) {}

    public record PipelineStatusDto(
            String providerMode,
            String modelName,
            boolean externalConfigured,
            Long caseId,
            Long versionId,
            ProductionStatus productionStatus,
            List<JobDto> jobs
    ) {}

    @Transactional(readOnly = true)
    public PipelineStatusDto getCaseJobs(Long caseId) {
        DetectiveCase c = caseRepo.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vụ án #" + caseId));
        List<JobDto> jobs = jobRepo.findByCaseIdOrderByCreatedAtDesc(caseId).stream()
                .map(this::toDto)
                .toList();
        return new PipelineStatusDto(
                llmClient.getProviderMode(),
                llmClient.getModelName(),
                llmClient.isExternalConfigured(),
                caseId,
                c.getCurrentVersionId(),
                c.getProductionStatus(),
                jobs
        );
    }

    @Transactional(readOnly = true)
    public JobDto getJob(Long jobId) {
        CaseGenerationJob job = jobRepo.findById(jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy AI Job #" + jobId));
        return toDto(job);
    }

    public PipelineStatusDto runProductionPipelineSync(Long caseId, Long versionId) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        if (!characterService.listCharacters(caseId, verId).isEmpty()
                || !evidenceService.listDocuments(caseId, verId).isEmpty()) {
            throw new IllegalStateException("Phiên bản hiện tại đã có dữ liệu nội dung. Hãy tạo phiên bản nháp trống mới trước khi chạy AI Pipeline.");
        }
        executePipelineInternal(caseId, verId);
        return getCaseJobs(caseId);
    }

    @Async
    public void runProductionPipelineAsync(Long caseId, Long versionId) {
        try {
            executePipelineInternal(caseId, versionId);
        } catch (Exception ex) {
            log.error("Async AI pipeline failed for case #{}: {}", caseId, ex.getMessage(), ex);
        }
    }

    public void markPipelineQueued(Long caseId, Long versionId) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        if (!characterService.listCharacters(caseId, verId).isEmpty()
                || !evidenceService.listDocuments(caseId, verId).isEmpty()) {
            throw new IllegalStateException("Phiên bản hiện tại đã có dữ liệu nội dung. Hãy tạo phiên bản nháp trống mới trước khi chạy AI Pipeline.");
        }
        DetectiveCase dc = ctx.detectiveCase();
        dc.setProductionStatus(ProductionStatus.GENERATING);
        caseRepo.save(dc);
    }

    protected void executePipelineInternal(Long caseId, Long versionId) {
        DetectiveCase dc = caseRepo.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vụ án #" + caseId));
        dc.setProductionStatus(ProductionStatus.GENERATING);
        caseRepo.save(dc);

        String baseContextJson = buildContextJson(dc, Map.of());
        Map<String, Object> accumulatedContext = new LinkedHashMap<>();

        try {
            // Stage 1: Research / Concept Generation
            JsonNode researchNode = executeStage(caseId, versionId, "RESEARCH_CONCEPT",
                    "research-concept.schema.json",
                    "Bạn là chuyên gia thiết kế vụ án trinh thám. Trả về JSON đúng schema, không spoiler.",
                    "Tạo concept điều tra cho vụ án '" + dc.getTitle() + "' (" + dc.getContentType() + ", " + dc.getDifficulty() + ").",
                    baseContextJson);
            accumulatedContext.put("research", researchNode);

            // Stage 2: Character Construction (before Story Architecture so culpritCharCode references valid characters)
            JsonNode charNode = executeStage(caseId, versionId, "CHARACTER_CONSTRUCTION",
                    "character-construction.schema.json",
                    "Bạn xây dựng hệ thống nhân vật nghi phạm, nhân chứng và quan hệ công khai. Chỉ trả về JSON đúng schema.",
                    "Tạo nhân vật và quan hệ cho vụ án '" + dc.getTitle() + "' ở độ khó " + dc.getDifficulty() + ".",
                    buildContextJson(dc, accumulatedContext));
            persistCharacters(caseId, versionId, charNode);
            accumulatedContext.put("characters", charNode.path("characters"));

            // Stage 3: Story Architecture (Seals True Scenario + Motives into Sealed Vault; writes public Hypotheses)
            JsonNode storyNode = executeStage(caseId, versionId, "STORY_ARCHITECTURE",
                    "story-architecture.schema.json",
                    "Bạn xây dựng sự thật vụ án (True Scenario) và các giả thuyết cạnh tranh. Chỉ trả về JSON đúng schema.",
                    "Xây dựng sự thật vụ án, động cơ và tối thiểu 2 giả thuyết cạnh tranh cho '" + dc.getTitle() + "'.",
                    buildContextJson(dc, accumulatedContext));
            persistStoryArchitecture(caseId, versionId, storyNode);
            accumulatedContext.put("hypotheses", storyNode.path("hypotheses"));

            // Stage 4: Master Timeline Construction (Public events -> timeline table; True master timeline -> Sealed Vault)
            JsonNode timelineNode = executeStage(caseId, versionId, "MASTER_TIMELINE_CONSTRUCTION",
                    "timeline-construction.schema.json",
                    "Bạn xây dựng timeline công khai và master timeline bí mật nhất quán. Chỉ trả về JSON đúng schema.",
                    "Tạo publicEvents và sealedMasterTimeline cho '" + dc.getTitle() + "'.",
                    buildContextJson(dc, accumulatedContext));
            persistTimeline(caseId, versionId, timelineNode);
            accumulatedContext.put("events", timelineNode.path("publicEvents"));

            // Stage 5: Evidence Construction (Documents + Evidence + Graph edges -> public tables; Answers -> Sealed Vault)
            JsonNode evidenceNode = executeStage(caseId, versionId, "EVIDENCE_CONSTRUCTION",
                    "evidence-construction.schema.json",
                    "Bạn xây dựng tài liệu điều tra, bằng chứng có mục đích rõ ràng và Evidence Graph. Chỉ trả về JSON đúng schema.",
                    "Tạo documents, evidence, relations và sealedEvidenceAnswers cho '" + dc.getTitle() + "'.",
                    buildContextJson(dc, accumulatedContext));
            persistEvidence(caseId, versionId, evidenceNode);

            // Stage 6: Gameplay Construction (Chapters, ChapterDocs, Questions, Challenges)
            JsonNode gameplayNode = executeStage(caseId, versionId, "GAMEPLAY_CONSTRUCTION",
                    "gameplay-construction.schema.json",
                    "Bạn thiết kế cấu trúc chặng điều tra, câu hỏi và thử thách suy luận. Chỉ trả về JSON đúng schema.",
                    "Tạo chapters, questions và challenges cho '" + dc.getTitle() + "' (" + dc.getDifficulty() + ").",
                    buildContextJson(dc, accumulatedContext));
            persistGameplay(caseId, versionId, gameplayNode);

            // Stage 7: Ending Construction (Public endings -> Gameplay; Secret epilogues & conditions -> Sealed Vault)
            JsonNode endingNode = executeStage(caseId, versionId, "ENDING_CONSTRUCTION",
                    "ending-construction.schema.json",
                    "Bạn thiết kế các nhánh ending phụ thuộc chất lượng suy luận của đội chơi. Chỉ trả về JSON đúng schema.",
                    "Tạo các ending và điều kiện cho '" + dc.getTitle() + "'.",
                    buildContextJson(dc, accumulatedContext));
            persistEndings(caseId, versionId, endingNode);

            // Stage 8: Difficulty Assessment (Deterministic structural assessment)
            runDifficultyStage(caseId, versionId);

            dc = caseRepo.findById(caseId).orElseThrow();
            dc.setProductionStatus(ProductionStatus.VALIDATING);
            caseRepo.save(dc);

            auditService.record(caseId, versionId, "AI_PIPELINE_COMPLETED", "case_generation_jobs",
                    Map.of("providerMode", llmClient.getProviderMode(), "model", llmClient.getModelName()), false);
        } catch (Exception ex) {
            dc = caseRepo.findById(caseId).orElse(null);
            if (dc != null) {
                dc.setProductionStatus(ProductionStatus.DRAFT);
                caseRepo.save(dc);
            }
            throw new IllegalStateException("AI Production Pipeline thất bại: " + ex.getMessage(), ex);
        }
    }

    private JsonNode executeStage(
            Long caseId,
            Long versionId,
            String stageName,
            String schemaFile,
            String systemPrompt,
            String userPrompt,
            String contextJson
    ) {
        int maxRetries = Math.max(0, properties.getAi().getMaxRetries());
        CaseGenerationJob job = new CaseGenerationJob();
        job.setCaseId(caseId);
        job.setVersionId(versionId);
        job.setPipelineStage(stageName);
        job.setStatus(JobStatus.RUNNING);
        job.setMaxRetries(maxRetries);
        job.setInputPayloadJson(contextJson);
        job.setStartedAt(Instant.now());
        job = jobRepo.save(job);

        Exception lastError = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                if (attempt > 0) {
                    job.setStatus(JobStatus.RETRYING);
                    job.setRetryCount(attempt);
                    job = jobRepo.save(job);
                }
                String raw = llmClient.generateStructuredJson(stageName, systemPrompt, userPrompt, contextJson);
                JsonNode validated = schemaValidator.parseAndValidate(raw, schemaFile);

                job.setStatus(JobStatus.COMPLETED);
                job.setOutputPayloadJson(redactSecretsForJobLog(validated));
                job.setErrorMessage(null);
                job.setFinishedAt(Instant.now());
                jobRepo.save(job);
                return validated;
            } catch (Exception ex) {
                lastError = ex;
                log.warn("Stage {} attempt {}/{} failed for case #{}: {}", stageName, attempt + 1, maxRetries + 1, caseId, ex.getMessage());
            }
        }

        job.setStatus(JobStatus.FAILED);
        job.setErrorMessage(lastError != null ? lastError.getMessage() : "Unknown AI stage error");
        job.setFinishedAt(Instant.now());
        jobRepo.save(job);
        throw new IllegalStateException("Stage " + stageName + " thất bại sau " + (maxRetries + 1) + " lần thử: "
                + (lastError != null ? lastError.getMessage() : ""));
    }

    private void runDifficultyStage(Long caseId, Long versionId) {
        CaseGenerationJob job = new CaseGenerationJob();
        job.setCaseId(caseId);
        job.setVersionId(versionId);
        job.setPipelineStage("DIFFICULTY_ASSESSMENT");
        job.setStatus(JobStatus.RUNNING);
        job.setMaxRetries(0);
        job.setStartedAt(Instant.now());
        job = jobRepo.save(job);
        try {
            var assessment = difficultyEngine.evaluateCaseDifficulty(caseId, versionId, true);
            job.setStatus(JobStatus.COMPLETED);
            job.setOutputPayloadJson(objectMapper.writeValueAsString(assessment));
            job.setFinishedAt(Instant.now());
            jobRepo.save(job);
        } catch (Exception ex) {
            job.setStatus(JobStatus.FAILED);
            job.setErrorMessage(ex.getMessage());
            job.setFinishedAt(Instant.now());
            jobRepo.save(job);
            throw new IllegalStateException("Stage DIFFICULTY_ASSESSMENT lỗi: " + ex.getMessage(), ex);
        }
    }

    private void persistCharacters(Long caseId, Long versionId, JsonNode charNode) {
        for (JsonNode ch : charNode.path("characters")) {
            characterService.createCharacter(caseId, versionId, new CharacterService.CharacterUpsertRequest(
                    ch.path("charCode").asText(),
                    ch.path("name").asText(),
                    CaseCharacter.CharacterRoleType.valueOf(ch.path("roleType").asText()),
                    ch.path("occupation").isNull() ? null : ch.path("occupation").asText(null),
                    ch.path("publicBio").asText(),
                    ch.path("alibiSummary").isNull() ? null : ch.path("alibiSummary").asText(null),
                    null
            ));
        }
        for (JsonNode rel : charNode.path("relationships")) {
            characterService.createRelationship(caseId, versionId, new CharacterService.RelationshipCreateRequest(
                    rel.path("fromCharCode").asText(),
                    rel.path("toCharCode").asText(),
                    rel.path("relationType").asText(),
                    rel.path("publicDescription").asText()
            ));
        }
    }

    private void persistStoryArchitecture(Long caseId, Long versionId, JsonNode storyNode) throws Exception {
        for (JsonNode hyp : storyNode.path("hypotheses")) {
            storyService.createHypothesis(caseId, versionId, new StoryService.HypothesisUpsertRequest(
                    hyp.path("hypothesisCode").asText(),
                    hyp.path("title").asText(),
                    hyp.path("description").asText(),
                    hyp.path("suspectCharCode").isNull() ? null : hyp.path("suspectCharCode").asText(null),
                    hyp.path("competingHypothesis").asBoolean(true)
            ));
        }

        Map<String, Object> sealedSolution = new LinkedHashMap<>();
        sealedSolution.put("trueScenario", storyNode.path("trueScenario").asText());
        sealedSolution.put("culpritCharCode", storyNode.path("culpritCharCode").asText());
        sealedSolution.put("accompliceCharCodes", storyNode.path("accompliceCharCodes"));
        sealedSolution.put("trueMotives", storyNode.path("trueMotives").asText());
        sealedSolution.put("hiddenFacts", storyNode.path("hiddenFacts"));
        sealedVaultService.storeSolution(caseId, versionId, objectMapper.writeValueAsString(sealedSolution));
    }

    private void persistTimeline(Long caseId, Long versionId, JsonNode timelineNode) throws Exception {
        for (JsonNode ev : timelineNode.path("publicEvents")) {
            timelineService.createEvent(caseId, versionId, new TimelineService.TimelineUpsertRequest(
                    ev.path("eventCode").asText(),
                    ev.path("sequenceOrder").asInt(1),
                    ev.path("timeLabel").asText(),
                    null,
                    ev.path("title").asText(),
                    ev.path("description").asText(),
                    null,
                    ev.path("involvedCharCodes").isNull() ? null : ev.path("involvedCharCodes").asText(null),
                    ev.path("disputed").asBoolean(false)
            ));
        }
        sealedVaultService.storeTimeline(caseId, versionId,
                objectMapper.writeValueAsString(timelineNode.path("sealedMasterTimeline")));
    }

    private void persistEvidence(Long caseId, Long versionId, JsonNode evidenceNode) throws Exception {
        for (JsonNode doc : evidenceNode.path("documents")) {
            evidenceService.createDocument(caseId, versionId, new EvidenceService.DocumentUpsertRequest(
                    doc.path("docCode").asText(),
                    CaseDocument.DocumentType.valueOf(doc.path("docType").asText()),
                    doc.path("title").asText(),
                    doc.path("contentBody").asText(),
                    doc.path("authorCharCode").isNull() ? null : doc.path("authorCharCode").asText(null),
                    null,
                    null,
                    true
            ));
        }
        for (JsonNode ev : evidenceNode.path("evidence")) {
            evidenceService.createEvidence(caseId, versionId, new EvidenceService.EvidenceUpsertRequest(
                    ev.path("evidenceCode").asText(),
                    ev.path("docCode").asText(),
                    ev.path("title").asText(),
                    CaseEvidence.EvidencePurpose.valueOf(ev.path("purpose").asText()),
                    ev.path("summary").asText(),
                    ev.path("redHerring").asBoolean(false)
            ));
        }
        for (JsonNode rel : evidenceNode.path("relations")) {
            evidenceService.createRelation(caseId, versionId, new EvidenceService.RelationCreateRequest(
                    EvidenceRelation.GraphNodeType.valueOf(rel.path("sourceNodeType").asText()),
                    rel.path("sourceNodeCode").asText(),
                    EvidenceRelation.GraphNodeType.valueOf(rel.path("targetNodeType").asText()),
                    rel.path("targetNodeCode").asText(),
                    EvidenceRelation.GraphRelationType.valueOf(rel.path("relationType").asText()),
                    rel.path("rationale").asText(),
                    rel.path("proofDocCode").asText()
            ));
        }
        sealedVaultService.storeEvidenceAnswers(caseId, versionId,
                objectMapper.writeValueAsString(evidenceNode.path("sealedEvidenceAnswers")));
    }

    private void persistGameplay(Long caseId, Long versionId, JsonNode gameplayNode) throws Exception {
        for (JsonNode ch : gameplayNode.path("chapters")) {
            String chCode = ch.path("chapterCode").asText();
            gameplayService.createChapter(caseId, versionId, new GameplayService.ChapterUpsertRequest(
                    chCode,
                    ch.path("chapterOrder").asInt(1),
                    ch.path("title").asText(),
                    ch.path("briefing").asText(),
                    null
            ));
            int order = 1;
            for (JsonNode docCode : ch.path("docCodes")) {
                gameplayService.attachDocument(caseId, chCode, versionId,
                        new GameplayService.ChapterDocAttachRequest(docCode.asText(), order++));
            }
        }
        for (JsonNode q : gameplayNode.path("questions")) {
            String optionsJson = q.has("options") ? objectMapper.writeValueAsString(q.get("options")) : "[]";
            gameplayService.createQuestion(caseId, versionId, new GameplayService.QuestionCreateRequest(
                    q.path("chapterCode").asText(),
                    q.path("questionCode").asText(),
                    q.path("prompt").asText(),
                    CaseQuestion.QuestionType.valueOf(q.path("questionType").asText()),
                    optionsJson,
                    q.path("maxPoints").asInt(10)
            ));
        }
        for (JsonNode chl : gameplayNode.path("challenges")) {
            gameplayService.createChallenge(caseId, versionId, new GameplayService.ChallengeCreateRequest(
                    chl.path("chapterCode").asText(),
                    chl.path("challengeCode").asText(),
                    chl.path("title").asText(),
                    CaseChallenge.ChallengeType.valueOf(chl.path("challengeType").asText()),
                    "{}"
            ));
        }
    }

    private void persistEndings(Long caseId, Long versionId, JsonNode endingNode) throws Exception {
        for (JsonNode end : endingNode.path("endings")) {
            String endCode = end.path("endingCode").asText();
            gameplayService.createEnding(caseId, versionId, new GameplayService.EndingUpsertRequest(
                    endCode,
                    end.path("title").asText(),
                    CaseEnding.EndingTier.valueOf(end.path("endingTier").asText()),
                    end.path("publicSummary").asText()
            ));
            gameplayService.createEndingCondition(caseId, versionId, new GameplayService.EndingConditionCreateRequest(
                    endCode,
                    null,
                    end.path("conditionType").asText(),
                    end.path("publicRuleDescription").asText(),
                    "{}"
            ));
            sealedVaultService.storeEndingCondition(caseId, versionId, endCode,
                    objectMapper.writeValueAsString(end.path("sealedRuleAndEpilogue")));
        }
    }

    private String redactSecretsForJobLog(JsonNode validated) {
        try {
            JsonNode copy = validated.deepCopy();
            if (copy instanceof ObjectNode obj) {
                for (String secretField : List.of(
                        "trueScenario", "culpritCharCode", "accompliceCharCodes",
                        "trueMotives", "hiddenFacts", "sealedMasterTimeline", "sealedEvidenceAnswers"
                )) {
                    if (obj.has(secretField)) {
                        obj.put(secretField, "[SEALED_IN_VAULT]");
                    }
                }
                if (obj.has("endings") && obj.get("endings") instanceof ArrayNode arr) {
                    for (JsonNode item : arr) {
                        if (item instanceof ObjectNode endObj && endObj.has("sealedRuleAndEpilogue")) {
                            endObj.put("sealedRuleAndEpilogue", "[SEALED_IN_VAULT]");
                        }
                    }
                }
            }
            return objectMapper.writeValueAsString(copy);
        } catch (Exception ex) {
            return "{\"redacted\":true}";
        }
    }

    private String buildContextJson(DetectiveCase dc, Map<String, Object> extras) {
        try {
            Map<String, Object> ctx = new LinkedHashMap<>();
            ctx.put("caseCode", dc.getCaseCode());
            ctx.put("title", dc.getTitle());
            ctx.put("publicDescription", dc.getPublicDescription());
            ctx.put("contentType", dc.getContentType().name());
            ctx.put("difficulty", dc.getDifficulty().name());
            ctx.putAll(extras);
            return objectMapper.writeValueAsString(ctx);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private JobDto toDto(CaseGenerationJob j) {
        return new JobDto(
                j.getId(), j.getCaseId(), j.getVersionId(), j.getPipelineStage(),
                j.getStatus(), j.getRetryCount(), j.getMaxRetries(),
                j.getOutputPayloadJson(), j.getErrorMessage(),
                j.getCreatedAt(), j.getStartedAt(), j.getFinishedAt()
        );
    }
}
