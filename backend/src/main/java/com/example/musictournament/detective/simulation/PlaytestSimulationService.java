package com.example.musictournament.detective.simulation;

import com.example.musictournament.detective.cases.CaseVersionGuardService;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.evidence.*;
import com.example.musictournament.detective.gameplay.*;
import com.example.musictournament.detective.simulation.CaseSimulationRun.PlaytestPersona;
import com.example.musictournament.detective.story.CaseHypothesisRepository;
import com.example.musictournament.detective.timeline.CaseTimelineEvent;
import com.example.musictournament.detective.timeline.CaseTimelineEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class PlaytestSimulationService {

    private final CaseSimulationRunRepository simRepo;
    private final CaseVersionGuardService versionGuard;
    private final CaseDocumentRepository docRepo;
    private final CaseEvidenceRepository evidenceRepo;
    private final EvidenceRelationRepository relationRepo;
    private final CaseTimelineEventRepository timelineRepo;
    private final CaseHypothesisRepository hypothesisRepo;
    private final CaseChapterRepository chapterRepo;
    private final CaseChapterDocumentRepository chapterDocRepo;
    private final CaseQuestionRepository questionRepo;
    private final CaseEndingRepository endingRepo;
    private final CaseAuditService auditService;
    private final ObjectMapper objectMapper;

    public PlaytestSimulationService(
            CaseSimulationRunRepository simRepo,
            CaseVersionGuardService versionGuard,
            CaseDocumentRepository docRepo,
            CaseEvidenceRepository evidenceRepo,
            EvidenceRelationRepository relationRepo,
            CaseTimelineEventRepository timelineRepo,
            CaseHypothesisRepository hypothesisRepo,
            CaseChapterRepository chapterRepo,
            CaseChapterDocumentRepository chapterDocRepo,
            CaseQuestionRepository questionRepo,
            CaseEndingRepository endingRepo,
            CaseAuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.simRepo = simRepo;
        this.versionGuard = versionGuard;
        this.docRepo = docRepo;
        this.evidenceRepo = evidenceRepo;
        this.relationRepo = relationRepo;
        this.timelineRepo = timelineRepo;
        this.hypothesisRepo = hypothesisRepo;
        this.chapterRepo = chapterRepo;
        this.chapterDocRepo = chapterDocRepo;
        this.questionRepo = questionRepo;
        this.endingRepo = endingRepo;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public record SimulationRunDto(
            Long id,
            PlaytestPersona personaStyle,
            double completionRate,
            double guessRiskScore,
            String endingReachedCode,
            String missedEvidenceJson,
            String findingsJson,
            boolean humanPlaytestRequired,
            Instant executedAt
    ) {}

    public record SimulationSummaryDto(
            Long caseId,
            Long versionId,
            boolean completedAllPersonas,
            double averageCompletionRate,
            double maxGuessRiskScore,
            boolean humanPlaytestRequired,
            String notice,
            List<SimulationRunDto> runs
    ) {}

    @Transactional(readOnly = true)
    public SimulationSummaryDto getSimulationSummary(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        List<SimulationRunDto> runs = simRepo.findByCaseIdAndVersionIdOrderByExecutedAtDescIdDesc(caseId, verId)
                .stream().map(this::toDto).toList();
        return buildSummary(caseId, verId, runs);
    }

    @Transactional
    public SimulationSummaryDto runAllPersonas(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        Long verId = ctx.version().getId();

        List<CaseDocument> docs = docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, verId);
        List<CaseEvidence> evidences = evidenceRepo.findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(caseId, verId);
        List<EvidenceRelation> edges = relationRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, verId);
        List<CaseTimelineEvent> events = timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, verId);
        var hypotheses = hypothesisRepo.findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(caseId, verId);
        var chapters = chapterRepo.findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(caseId, verId);
        var chDocs = chapterDocRepo.findByCaseIdAndVersionIdOrderByUnlockOrderAscIdAsc(caseId, verId);
        var questions = questionRepo.findByCaseIdAndVersionIdOrderByQuestionCodeAsc(caseId, verId);
        var endings = endingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(caseId, verId);

        simRepo.deleteByCaseIdAndVersionId(caseId, verId);

        Set<String> attachedDocs = new HashSet<>();
        chDocs.forEach(cd -> attachedDocs.add(cd.getDocCode()));
        List<String> unattachedDocs = docs.stream()
                .map(CaseDocument::getDocCode)
                .filter(code -> !attachedDocs.contains(code))
                .toList();

        String trueSolveEnding = endings.stream()
                .filter(e -> e.getEndingTier() == CaseEnding.EndingTier.TRUE_SOLVE)
                .map(CaseEnding::getEndingCode)
                .findFirst()
                .orElse(endings.isEmpty() ? null : endings.get(0).getEndingCode());

        List<SimulationRunDto> results = new ArrayList<>();
        for (PlaytestPersona persona : PlaytestPersona.values()) {
            CaseSimulationRun run = simulatePersona(
                    caseId, verId, persona, docs, evidences, edges, events,
                    hypotheses.size(), chapters.size(), questions.size(), endings.size(),
                    unattachedDocs, trueSolveEnding
            );
            results.add(toDto(simRepo.save(run)));
        }

        auditService.record(caseId, verId, "PLAYTEST_SIMULATION_RUN", "case_simulation_runs",
                Map.of("personaCount", results.size()), false);

        return buildSummary(caseId, verId, results);
    }

    private CaseSimulationRun simulatePersona(
            Long caseId,
            Long verId,
            PlaytestPersona persona,
            List<CaseDocument> docs,
            List<CaseEvidence> evidences,
            List<EvidenceRelation> edges,
            List<CaseTimelineEvent> events,
            int hypothesisCount,
            int chapterCount,
            int questionCount,
            int endingCount,
            List<String> unattachedDocs,
            String trueSolveEnding
    ) {
        long contradictions = evidences.stream()
                .filter(e -> e.getPurpose() == CaseEvidence.EvidencePurpose.CREATE_CONTRADICTION
                        || e.getPurpose() == CaseEvidence.EvidencePurpose.REFUTE_HYPOTHESIS)
                .count();
        long statements = docs.stream()
                .filter(d -> d.getDocType() == CaseDocument.DocumentType.WITNESS_STATEMENT
                        || d.getDocType() == CaseDocument.DocumentType.SUSPECT_STATEMENT)
                .count();
        long disputedEvents = events.stream().filter(CaseTimelineEvent::isDisputed).count();

        double completion = 0.0;
        double guessRisk = 0.8;
        List<String> missed = new ArrayList<>(unattachedDocs);
        Map<String, Object> findings = new LinkedHashMap<>();

        switch (persona) {
            case DOCUMENT_READER -> {
                double docCoverage = docs.isEmpty() ? 0 : (double) (docs.size() - unattachedDocs.size()) / docs.size();
                completion = Math.min(1.0, 0.4 + 0.4 * docCoverage + (evidences.size() >= 3 ? 0.2 : 0.0));
                guessRisk = unattachedDocs.isEmpty() && evidences.size() >= 3 ? 0.15 : 0.55;
                findings.put("taskClarity", chapterCount >= 1 ? "CLEAR" : "MISSING_CHAPTERS");
                findings.put("reachableDocsRatio", Math.round(docCoverage * 100.0) / 100.0);
            }
            case TESTIMONY_FOCUSED -> {
                completion = Math.min(1.0, (statements > 0 ? 0.5 : 0.2) + (contradictions > 0 ? 0.45 : 0.0));
                guessRisk = (statements > 0 && contradictions > 0) ? 0.22 : 0.65;
                if (contradictions == 0) missed.add("NO_CONTRADICTION_EVIDENCE");
                findings.put("statementDocs", statements);
                findings.put("contradictionsFound", contradictions);
            }
            case TIMELINE_FOCUSED -> {
                completion = Math.min(1.0, (events.size() >= 3 ? 0.55 : 0.25) + (disputedEvents > 0 ? 0.4 : 0.1));
                guessRisk = (events.size() >= 3 && disputedEvents > 0) ? 0.20 : 0.60;
                findings.put("timelineEvents", events.size());
                findings.put("disputedEvents", disputedEvents);
            }
            case SKEPTICAL_GROUP -> {
                boolean hasRefuteEdge = edges.stream().anyMatch(e ->
                        e.getRelationType() == EvidenceRelation.GraphRelationType.REFUTES
                                || e.getRelationType() == EvidenceRelation.GraphRelationType.CONTRADICTS);
                completion = Math.min(1.0, (hypothesisCount >= 2 ? 0.45 : 0.15)
                        + (hasRefuteEdge ? 0.45 : 0.05) + (edges.size() >= 2 ? 0.1 : 0.0));
                guessRisk = (hypothesisCount >= 2 && hasRefuteEdge) ? 0.18 : 0.72;
                if (!hasRefuteEdge) missed.add("NO_REFUTE_OR_CONTRADICT_EDGE");
                findings.put("competingHypotheses", hypothesisCount);
                findings.put("graphEdges", edges.size());
            }
            case COLLABORATIVE_DEBATE -> {
                completion = Math.min(1.0, (chapterCount >= 1 ? 0.35 : 0.0)
                        + (questionCount >= 1 ? 0.3 : 0.0)
                        + (endingCount >= 2 ? 0.3 : 0.05));
                guessRisk = (chapterCount >= 1 && questionCount >= 1 && endingCount >= 2) ? 0.16 : 0.58;
                findings.put("chapters", chapterCount);
                findings.put("questions", questionCount);
                findings.put("endings", endingCount);
            }
        }

        CaseSimulationRun run = new CaseSimulationRun();
        run.setCaseId(caseId);
        run.setVersionId(verId);
        run.setPersonaStyle(persona);
        run.setCompletionRate(Math.round(completion * 100.0) / 100.0);
        run.setGuessRiskScore(Math.round(guessRisk * 100.0) / 100.0);
        run.setEndingReachedCode(completion >= 0.7 ? trueSolveEnding : null);
        run.setHumanPlaytestRequired(true);

        try {
            run.setMissedEvidenceJson(objectMapper.writeValueAsString(missed));
            run.setFindingsJson(objectMapper.writeValueAsString(findings));
        } catch (Exception ex) {
            run.setMissedEvidenceJson("[]");
            run.setFindingsJson("{}");
        }
        return run;
    }

    private SimulationSummaryDto buildSummary(Long caseId, Long verId, List<SimulationRunDto> runs) {
        boolean allDone = runs.stream().map(SimulationRunDto::personaStyle).distinct().count() == PlaytestPersona.values().length;
        double avgCompletion = runs.isEmpty() ? 0.0
                : Math.round(runs.stream().mapToDouble(SimulationRunDto::completionRate).average().orElse(0.0) * 100.0) / 100.0;
        double maxGuessRisk = runs.isEmpty() ? 1.0
                : runs.stream().mapToDouble(SimulationRunDto::guessRiskScore).max().orElse(1.0);

        return new SimulationSummaryDto(
                caseId,
                verId,
                allDone,
                avgCompletion,
                maxGuessRisk,
                true,
                "AI Simulation là công cụ phát hiện điểm mù cấu trúc; vẫn cần human playtest trước khi phát hành cho nhóm.",
                runs
        );
    }

    private SimulationRunDto toDto(CaseSimulationRun r) {
        return new SimulationRunDto(
                r.getId(), r.getPersonaStyle(), r.getCompletionRate(), r.getGuessRiskScore(),
                r.getEndingReachedCode(), r.getMissedEvidenceJson(), r.getFindingsJson(),
                r.isHumanPlaytestRequired(), r.getExecutedAt()
        );
    }
}
