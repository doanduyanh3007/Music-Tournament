package com.example.musictournament.detective.cases;

import com.example.musictournament.detective.character.CaseCharacter;
import com.example.musictournament.detective.character.CaseCharacterRepository;
import com.example.musictournament.detective.character.CaseRelationshipRepository;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.evidence.CaseDocumentRepository;
import com.example.musictournament.detective.evidence.CaseEvidence;
import com.example.musictournament.detective.evidence.CaseEvidenceRepository;
import com.example.musictournament.detective.evidence.EvidenceRelationRepository;
import com.example.musictournament.detective.gameplay.CaseChapterRepository;
import com.example.musictournament.detective.gameplay.CaseEndingRepository;
import com.example.musictournament.detective.story.CaseHypothesisRepository;
import com.example.musictournament.detective.timeline.CaseTimelineEvent;
import com.example.musictournament.detective.timeline.CaseTimelineEventRepository;
import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class DifficultyEngineService {

    private final DifficultyConfigRepository configRepo;
    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionGuardService versionGuard;
    private final CaseCharacterRepository charRepo;
    private final CaseRelationshipRepository relRepo;
    private final CaseTimelineEventRepository timelineRepo;
    private final CaseDocumentRepository docRepo;
    private final CaseEvidenceRepository evidenceRepo;
    private final EvidenceRelationRepository edgeRepo;
    private final CaseHypothesisRepository hypothesisRepo;
    private final CaseChapterRepository chapterRepo;
    private final CaseEndingRepository endingRepo;
    private final CaseAuditService auditService;

    public DifficultyEngineService(
            DifficultyConfigRepository configRepo,
            DetectiveCaseRepository caseRepo,
            CaseVersionGuardService versionGuard,
            CaseCharacterRepository charRepo,
            CaseRelationshipRepository relRepo,
            CaseTimelineEventRepository timelineRepo,
            CaseDocumentRepository docRepo,
            CaseEvidenceRepository evidenceRepo,
            EvidenceRelationRepository edgeRepo,
            CaseHypothesisRepository hypothesisRepo,
            CaseChapterRepository chapterRepo,
            CaseEndingRepository endingRepo,
            CaseAuditService auditService
    ) {
        this.configRepo = configRepo;
        this.caseRepo = caseRepo;
        this.versionGuard = versionGuard;
        this.charRepo = charRepo;
        this.relRepo = relRepo;
        this.timelineRepo = timelineRepo;
        this.docRepo = docRepo;
        this.evidenceRepo = evidenceRepo;
        this.edgeRepo = edgeRepo;
        this.hypothesisRepo = hypothesisRepo;
        this.chapterRepo = chapterRepo;
        this.endingRepo = endingRepo;
        this.auditService = auditService;
    }

    @PostConstruct
    public void seedDefaultConfigs() {
        seedIfMissing(CaseDifficulty.EASY, 20, 2, 3, 1, 3, 2);
        seedIfMissing(CaseDifficulty.NORMAL, 40, 3, 5, 2, 5, 2);
        seedIfMissing(CaseDifficulty.HARD, 30, 4, 6, 3, 7, 3);
        seedIfMissing(CaseDifficulty.EXPERT, 10, 5, 8, 4, 9, 4);
    }

    private void seedIfMissing(CaseDifficulty d, int pct, int minS, int maxS, int minC, int minD, int minE) {
        if (!configRepo.existsById(d)) {
            configRepo.save(new DifficultyConfig(d, pct, minS, maxS, minC, minD, minE));
        }
    }

    public record DifficultyConfigDto(
            CaseDifficulty difficulty,
            int targetDistributionPercent,
            int minSuspects,
            int maxSuspects,
            int minChapters,
            int minDocuments,
            int minEndings
    ) {}

    public record DifficultyConfigUpdateRequest(
            @Min(0) @Max(100) int targetDistributionPercent,
            @Min(1) @Max(20) int minSuspects,
            @Min(1) @Max(20) int maxSuspects,
            @Min(1) @Max(20) int minChapters,
            @Min(1) @Max(50) int minDocuments,
            @Min(1) @Max(10) int minEndings
    ) {}

    public record DifficultyAssessmentDto(
            Long caseId,
            Long versionId,
            CaseDifficulty assignedDifficulty,
            int complexityScore,
            int suspectCount,
            int relationshipCount,
            int chapterCount,
            int documentCount,
            int evidenceCount,
            double indirectEvidenceRatio,
            int disputedTimelineCount,
            int competingHypothesisCount,
            int graphEdgeCount,
            int endingCount,
            String rationale
    ) {}

    @Transactional(readOnly = true)
    public List<DifficultyConfigDto> listConfigs() {
        return configRepo.findAll().stream()
                .map(c -> new DifficultyConfigDto(c.getDifficulty(), c.getTargetDistributionPercent(),
                        c.getMinSuspects(), c.getMaxSuspects(), c.getMinChapters(), c.getMinDocuments(), c.getMinEndings()))
                .toList();
    }

    @Transactional(readOnly = true)
    public DifficultyConfigDto getConfig(CaseDifficulty difficulty) {
        DifficultyConfig c = configRepo.findById(difficulty)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy cấu hình độ khó: " + difficulty));
        return new DifficultyConfigDto(c.getDifficulty(), c.getTargetDistributionPercent(),
                c.getMinSuspects(), c.getMaxSuspects(), c.getMinChapters(), c.getMinDocuments(), c.getMinEndings());
    }

    @Transactional
    public DifficultyConfigDto updateConfig(CaseDifficulty difficulty, DifficultyConfigUpdateRequest req) {
        if (req.maxSuspects() < req.minSuspects()) {
            throw new IllegalArgumentException("maxSuspects phải >= minSuspects.");
        }
        DifficultyConfig c = configRepo.findById(difficulty)
                .orElse(new DifficultyConfig(difficulty, req.targetDistributionPercent(),
                        req.minSuspects(), req.maxSuspects(), req.minChapters(), req.minDocuments(), req.minEndings()));
        c.setTargetDistributionPercent(req.targetDistributionPercent());
        c.setMinSuspects(req.minSuspects());
        c.setMaxSuspects(req.maxSuspects());
        c.setMinChapters(req.minChapters());
        c.setMinDocuments(req.minDocuments());
        c.setMinEndings(req.minEndings());
        c = configRepo.save(c);
        return new DifficultyConfigDto(c.getDifficulty(), c.getTargetDistributionPercent(),
                c.getMinSuspects(), c.getMaxSuspects(), c.getMinChapters(), c.getMinDocuments(), c.getMinEndings());
    }

    @Transactional
    public DifficultyAssessmentDto evaluateCaseDifficulty(Long caseId, Long versionId, boolean applyToCase) {
        var ctx = applyToCase
                ? versionGuard.requireEditableVersion(caseId, versionId)
                : versionGuard.requireReadableVersion(caseId, versionId);
        Long verId = ctx.version().getId();

        int suspects = (int) charRepo.countByCaseIdAndVersionIdAndRoleType(caseId, verId, CaseCharacter.CharacterRoleType.SUSPECT);
        int rels = relRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, verId).size();
        int chapters = chapterRepo.findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(caseId, verId).size();
        int docs = docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, verId).size();
        List<CaseEvidence> evidences = evidenceRepo.findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(caseId, verId);
        int evCount = evidences.size();

        long indirectCount = evidences.stream().filter(e ->
                e.isRedHerring()
                        || e.getPurpose() == CaseEvidence.EvidencePurpose.CREATE_CONTRADICTION
                        || e.getPurpose() == CaseEvidence.EvidencePurpose.REFUTE_HYPOTHESIS
                        || e.getPurpose() == CaseEvidence.EvidencePurpose.OPEN_NEW_LEAD
        ).count();
        double indirectRatio = evCount > 0 ? Math.round((indirectCount * 1000.0 / evCount)) / 1000.0 : 0.0;

        int disputedEvents = (int) timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, verId)
                .stream().filter(CaseTimelineEvent::isDisputed).count();
        int competingHypotheses = (int) hypothesisRepo.findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(caseId, verId)
                .stream().filter(h -> h.isCompetingHypothesis()).count();
        int edges = edgeRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, verId).size();
        int endings = endingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(caseId, verId).size();

        // Deterministic scoring based on reasoning steps, timeline disputes, indirect clues, and competing hypotheses
        int score = suspects * 4
                + rels * 2
                + chapters * 6
                + docs * 2
                + disputedEvents * 4
                + competingHypotheses * 5
                + edges * 2
                + endings * 3
                + (int) Math.round(indirectRatio * 20.0);

        CaseDifficulty evaluated;
        if (score >= 70 && chapters >= 3 && competingHypotheses >= 3) {
            evaluated = CaseDifficulty.EXPERT;
        } else if (score >= 48 && chapters >= 2 && indirectRatio >= 0.35) {
            evaluated = CaseDifficulty.HARD;
        } else if (score >= 28) {
            evaluated = CaseDifficulty.NORMAL;
        } else {
            evaluated = CaseDifficulty.EASY;
        }

        if (applyToCase) {
            DetectiveCase dc = ctx.detectiveCase();
            dc.setDifficulty(evaluated);
            caseRepo.save(dc);
            auditService.record(caseId, verId, "DIFFICULTY_EVALUATED", "detective_cases",
                    Map.of("score", score, "difficulty", evaluated.name()), false);
        }

        String rationale = String.format(
                "Score=%d (suspects=%d, chapters=%d, docs=%d, indirectRatio=%.2f, disputedEvents=%d, competingHypotheses=%d, graphEdges=%d, endings=%d)",
                score, suspects, chapters, docs, indirectRatio, disputedEvents, competingHypotheses, edges, endings
        );

        return new DifficultyAssessmentDto(
                caseId, verId, evaluated, score, suspects, rels, chapters, docs, evCount,
                indirectRatio, disputedEvents, competingHypotheses, edges, endings, rationale
        );
    }
}
