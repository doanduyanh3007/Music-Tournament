package com.example.musictournament.detective.validation;

import com.example.musictournament.detective.ai.LlmClient;
import com.example.musictournament.detective.character.CaseCharacter;
import com.example.musictournament.detective.character.CaseCharacterRepository;
import com.example.musictournament.detective.evidence.CaseDocument;
import com.example.musictournament.detective.evidence.CaseDocumentRepository;
import com.example.musictournament.detective.evidence.CaseEvidence;
import com.example.musictournament.detective.evidence.CaseEvidenceRepository;
import com.example.musictournament.detective.evidence.EvidenceRelation;
import com.example.musictournament.detective.evidence.EvidenceRelationRepository;
import com.example.musictournament.detective.story.CaseHypothesisRepository;
import com.example.musictournament.detective.timeline.CaseTimelineEvent;
import com.example.musictournament.detective.timeline.CaseTimelineEventRepository;
import com.example.musictournament.detective.validation.CaseValidationAgent.AuditorRole;
import com.example.musictournament.detective.validation.CaseValidationIssue.IssueSeverity;
import com.example.musictournament.detective.validation.StructuralValidatorService.IssueDraft;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class LogicalAuditorService {

    private final LlmClient llmClient;
    private final CaseCharacterRepository charRepo;
    private final CaseTimelineEventRepository timelineRepo;
    private final CaseDocumentRepository docRepo;
    private final CaseEvidenceRepository evidenceRepo;
    private final EvidenceRelationRepository edgeRepo;
    private final CaseHypothesisRepository hypothesisRepo;
    private final ObjectMapper objectMapper;

    public LogicalAuditorService(
            LlmClient llmClient,
            CaseCharacterRepository charRepo,
            CaseTimelineEventRepository timelineRepo,
            CaseDocumentRepository docRepo,
            CaseEvidenceRepository evidenceRepo,
            EvidenceRelationRepository edgeRepo,
            CaseHypothesisRepository hypothesisRepo,
            ObjectMapper objectMapper
    ) {
        this.llmClient = llmClient;
        this.charRepo = charRepo;
        this.timelineRepo = timelineRepo;
        this.docRepo = docRepo;
        this.evidenceRepo = evidenceRepo;
        this.edgeRepo = edgeRepo;
        this.hypothesisRepo = hypothesisRepo;
        this.objectMapper = objectMapper;
    }

    public record AgentAuditResult(
            AuditorRole role,
            String verdict,
            String reportJson,
            List<IssueDraft> issues
    ) {}

    public List<AgentAuditResult> runAllFiveAuditors(Long caseId, Long versionId) {
        var chars = charRepo.findByCaseIdAndVersionIdOrderByCharCodeAsc(caseId, versionId);
        var events = timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, versionId);
        var docs = docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, versionId);
        var evidences = evidenceRepo.findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(caseId, versionId);
        var edges = edgeRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, versionId);
        var hypotheses = hypothesisRepo.findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(caseId, versionId);

        List<AgentAuditResult> results = new ArrayList<>();
        results.add(runTimelineAuditor(events));
        results.add(runEvidenceAnalyst(docs, evidences, edges));
        results.add(runSuspectSimulator(chars, docs, evidences));
        results.add(runDefenseAttorney(hypotheses, edges));
        results.add(runChiefInvestigator(docs, evidences, edges, hypotheses));

        if (llmClient.isExternalConfigured()) {
            enrichWithExternalAuditIfNeeded(results, caseId, versionId);
        }
        return results;
    }

    private AgentAuditResult runTimelineAuditor(List<CaseTimelineEvent> events) {
        List<IssueDraft> issues = new ArrayList<>();
        Set<Integer> seenOrders = new HashSet<>();
        for (CaseTimelineEvent e : events) {
            if (!seenOrders.add(e.getSequenceOrder())) {
                issues.add(new IssueDraft("TIMELINE_AUDITOR", IssueSeverity.MEDIUM, "TIMELINE_ORDER",
                        e.getEventCode(), "Trùng thứ tự sequenceOrder=" + e.getSequenceOrder() + " tại " + e.getEventCode(),
                        "Kiểm tra xem hai sự kiện có thực sự xảy ra đồng thời hay cần tách thứ tự."));
            }
        }
        long disputed = events.stream().filter(CaseTimelineEvent::isDisputed).count();
        if (!events.isEmpty() && disputed == 0) {
            issues.add(new IssueDraft("TIMELINE_AUDITOR", IssueSeverity.LOW, "TIMELINE_TENSION",
                    "case_timelines", "Không có mốc thời gian nào có mâu thuẫn/tranh cãi.",
                    "Cân nhắc thêm ít nhất 1 mốc disputed để tạo điểm suy luận thời gian."));
        }
        String verdict = hasBlocking(issues) ? "WARN" : "PASS";
        return new AgentAuditResult(AuditorRole.TIMELINE_AUDITOR, verdict,
                toJson(Map.of("eventsAudited", events.size(), "disputedEvents", disputed, "issueCount", issues.size())),
                issues);
    }

    private AgentAuditResult runEvidenceAnalyst(List<CaseDocument> docs, List<CaseEvidence> evidences, List<EvidenceRelation> edges) {
        List<IssueDraft> issues = new ArrayList<>();
        Set<String> docsWithEvidence = new HashSet<>();
        evidences.forEach(e -> docsWithEvidence.add(e.getDocCode()));
        for (CaseDocument d : docs) {
            if (!docsWithEvidence.contains(d.getDocCode())) {
                issues.add(new IssueDraft("EVIDENCE_ANALYST", IssueSeverity.MEDIUM, "UNUSED_DOCUMENT",
                        d.getDocCode(), "Tài liệu " + d.getDocCode() + " chưa trích xuất được giá trị chứng minh nào.",
                        "Gắn bằng chứng hoặc xác định mục đích điều tra rõ ràng."));
            }
        }
        if (edges.size() < 2) {
            issues.add(new IssueDraft("EVIDENCE_ANALYST", IssueSeverity.HIGH, "INSUFFICIENT_PROOF_LINKS",
                    "evidence_relations", "Quá ít liên kết chứng minh trên Evidence Graph (< 2).",
                    "Bổ sung các cạnh SUPPORTS / CONTRADICTS kèm tài liệu chứng minh."));
        }
        String verdict = hasBlocking(issues) ? "FAIL" : "PASS";
        return new AgentAuditResult(AuditorRole.EVIDENCE_ANALYST, verdict,
                toJson(Map.of("documents", docs.size(), "evidences", evidences.size(), "graphEdges", edges.size())),
                issues);
    }

    private AgentAuditResult runSuspectSimulator(List<CaseCharacter> chars, List<CaseDocument> docs, List<CaseEvidence> evidences) {
        List<IssueDraft> issues = new ArrayList<>();
        long suspectsWithoutAlibi = chars.stream()
                .filter(c -> c.getRoleType() == CaseCharacter.CharacterRoleType.SUSPECT)
                .filter(c -> c.getAlibiSummary() == null || c.getAlibiSummary().isBlank())
                .count();
        if (suspectsWithoutAlibi > 0) {
            issues.add(new IssueDraft("SUSPECT_SIMULATOR", IssueSeverity.HIGH, "MISSING_ALIBI",
                    "case_characters", "Có " + suspectsWithoutAlibi + " nghi phạm chưa có lời khai/alibi công khai.",
                    "Bổ sung alibiSummary cho mọi nghi phạm để người chơi đối chiếu."));
        }
        long contradictionCount = evidences.stream()
                .filter(e -> e.getPurpose() == CaseEvidence.EvidencePurpose.CREATE_CONTRADICTION)
                .count();
        if (contradictionCount == 0 && !docs.isEmpty()) {
            issues.add(new IssueDraft("SUSPECT_SIMULATOR", IssueSeverity.MEDIUM, "NO_CONTRADICTION",
                    "case_evidence", "Chưa có bằng chứng mục đích CREATE_CONTRADICTION để phản bác lời khai.",
                    "Bổ sung ít nhất 1 điểm mâu thuẫn lời khai."));
        }
        String verdict = hasBlocking(issues) ? "FAIL" : "PASS";
        return new AgentAuditResult(AuditorRole.SUSPECT_SIMULATOR, verdict,
                toJson(Map.of("suspectsWithoutAlibi", suspectsWithoutAlibi, "contradictionClues", contradictionCount)),
                issues);
    }

    private AgentAuditResult runDefenseAttorney(List<com.example.musictournament.detective.story.CaseHypothesis> hypotheses, List<EvidenceRelation> edges) {
        List<IssueDraft> issues = new ArrayList<>();
        long competing = hypotheses.stream().filter(h -> h.isCompetingHypothesis()).count();
        boolean hasRefutation = edges.stream().anyMatch(e ->
                e.getRelationType() == EvidenceRelation.GraphRelationType.REFUTES
                        || e.getRelationType() == EvidenceRelation.GraphRelationType.CONTRADICTS);
        if (competing < 2) {
            issues.add(new IssueDraft("DEFENSE_ATTORNEY", IssueSeverity.HIGH, "SINGLE_HYPOTHESIS",
                    "case_hypotheses", "Luật sư bào chữa nhận thấy chỉ có < 2 giả thuyết cạnh tranh.",
                    "Cần ít nhất 2 giả thuyết hợp lý để tránh lộ đáp án sớm."));
        }
        if (!hasRefutation) {
            issues.add(new IssueDraft("DEFENSE_ATTORNEY", IssueSeverity.HIGH, "UNREFUTED_ALTERNATIVE",
                    "evidence_relations", "Chưa có liên kết REFUTES/CONTRADICTS loại trừ giả thuyết thay thế.",
                    "Bổ sung bằng chứng bác bỏ giả thuyết mồi."));
        }
        String verdict = hasBlocking(issues) ? "FAIL" : "PASS";
        return new AgentAuditResult(AuditorRole.DEFENSE_ATTORNEY, verdict,
                toJson(Map.of("competingHypotheses", competing, "hasRefutation", hasRefutation)),
                issues);
    }

    private AgentAuditResult runChiefInvestigator(
            List<CaseDocument> docs,
            List<CaseEvidence> evidences,
            List<EvidenceRelation> edges,
            List<com.example.musictournament.detective.story.CaseHypothesis> hypotheses
    ) {
        List<IssueDraft> issues = new ArrayList<>();
        long nonRedHerrings = evidences.stream().filter(e -> !e.isRedHerring()).count();
        boolean solvable = docs.size() >= 3 && nonRedHerrings >= 2 && edges.size() >= 2 && hypotheses.size() >= 2;
        if (!solvable) {
            issues.add(new IssueDraft("CHIEF_INVESTIGATOR", IssueSeverity.CRITICAL, "UNSOLVABLE_CHAIN",
                    "case_evidence", "Chuỗi dữ kiện công khai chưa đủ để đội chơi suy luận logic mà không đoán mò.",
                    "Đảm bảo có tối thiểu 3 tài liệu, 2 bằng chứng thật, 2 giả thuyết và liên kết đồ thị."));
        }
        String verdict = solvable ? "PASS" : "FAIL";
        return new AgentAuditResult(AuditorRole.CHIEF_INVESTIGATOR, verdict,
                toJson(Map.of("solvableWithoutGuessing", solvable, "nonRedHerringEvidence", nonRedHerrings)),
                issues);
    }

    private void enrichWithExternalAuditIfNeeded(List<AgentAuditResult> results, Long caseId, Long versionId) {
        try {
            String summary = toJson(Map.of(
                    "caseId", caseId,
                    "versionId", versionId,
                    "agentSummary", results.stream().map(r -> Map.of("role", r.role().name(), "verdict", r.verdict())).toList()
            ));
            String llmFeedback = llmClient.generateStructuredJson(
                    "LOGICAL_VALIDATION",
                    "Bạn là Chief Investigator kiểm tra sơ hở logic của vụ án trinh thám. Trả về JSON { \"additionalNote\": \"...\" }.",
                    "Đánh giá tóm tắt kiểm định: " + summary,
                    summary
            );
            JsonNode node = objectMapper.readTree(llmFeedback);
            if (node.has("additionalNote") && !node.get("additionalNote").asText().isBlank()) {
                // Informational note only; does not override critical/high issues
                results.get(results.size() - 1).issues().add(new IssueDraft(
                        "CHIEF_INVESTIGATOR", IssueSeverity.LOW, "LLM_AUDIT_NOTE",
                        "overall", node.get("additionalNote").asText(), "Tham khảo ghi chú từ AI Auditor."
                ));
            }
        } catch (Exception ignored) {
            // Do not fail deterministic validation if external LLM note fails
        }
    }

    private boolean hasBlocking(List<IssueDraft> issues) {
        return issues.stream().anyMatch(i -> i.severity() == IssueSeverity.CRITICAL || i.severity() == IssueSeverity.HIGH);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }
}
