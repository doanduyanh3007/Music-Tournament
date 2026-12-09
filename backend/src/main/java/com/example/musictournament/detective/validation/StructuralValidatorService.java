package com.example.musictournament.detective.validation;

import com.example.musictournament.detective.cases.ContentType;
import com.example.musictournament.detective.cases.DetectiveCase;
import com.example.musictournament.detective.character.CaseCharacter;
import com.example.musictournament.detective.character.CaseCharacterRepository;
import com.example.musictournament.detective.character.CaseRelationshipRepository;
import com.example.musictournament.detective.evidence.*;
import com.example.musictournament.detective.gameplay.*;
import com.example.musictournament.detective.research.CaseSourceRepository;
import com.example.musictournament.detective.sealed.SealedVaultService;
import com.example.musictournament.detective.story.CaseHypothesisRepository;
import com.example.musictournament.detective.timeline.CaseTimelineEventRepository;
import com.example.musictournament.detective.validation.CaseValidationIssue.IssueSeverity;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class StructuralValidatorService {

    private final CaseCharacterRepository charRepo;
    private final CaseRelationshipRepository relRepo;
    private final CaseTimelineEventRepository timelineRepo;
    private final CaseDocumentRepository docRepo;
    private final CaseEvidenceRepository evidenceRepo;
    private final EvidenceRelationRepository edgeRepo;
    private final CaseHypothesisRepository hypothesisRepo;
    private final CaseChapterRepository chapterRepo;
    private final CaseChapterDocumentRepository chapterDocRepo;
    private final CaseQuestionRepository questionRepo;
    private final CaseEndingRepository endingRepo;
    private final CaseEndingConditionRepository endingConditionRepo;
    private final CaseSourceRepository sourceRepo;
    private final SealedVaultService sealedVaultService;

    public StructuralValidatorService(
            CaseCharacterRepository charRepo,
            CaseRelationshipRepository relRepo,
            CaseTimelineEventRepository timelineRepo,
            CaseDocumentRepository docRepo,
            CaseEvidenceRepository evidenceRepo,
            EvidenceRelationRepository edgeRepo,
            CaseHypothesisRepository hypothesisRepo,
            CaseChapterRepository chapterRepo,
            CaseChapterDocumentRepository chapterDocRepo,
            CaseQuestionRepository questionRepo,
            CaseEndingRepository endingRepo,
            CaseEndingConditionRepository endingConditionRepo,
            CaseSourceRepository sourceRepo,
            SealedVaultService sealedVaultService
    ) {
        this.charRepo = charRepo;
        this.relRepo = relRepo;
        this.timelineRepo = timelineRepo;
        this.docRepo = docRepo;
        this.evidenceRepo = evidenceRepo;
        this.edgeRepo = edgeRepo;
        this.hypothesisRepo = hypothesisRepo;
        this.chapterRepo = chapterRepo;
        this.chapterDocRepo = chapterDocRepo;
        this.questionRepo = questionRepo;
        this.endingRepo = endingRepo;
        this.endingConditionRepo = endingConditionRepo;
        this.sourceRepo = sourceRepo;
        this.sealedVaultService = sealedVaultService;
    }

    public record IssueDraft(
            String agentRole,
            IssueSeverity severity,
            String category,
            String targetRef,
            String message,
            String suggestion
    ) {}

    public record StructuralResult(
            boolean structuralPassed,
            boolean securityPassed,
            List<IssueDraft> issues
    ) {}

    public StructuralResult validate(DetectiveCase dc, Long versionId) {
        Long caseId = dc.getId();
        List<IssueDraft> issues = new ArrayList<>();

        var characters = charRepo.findByCaseIdAndVersionIdOrderByCharCodeAsc(caseId, versionId);
        var relationships = relRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, versionId);
        var timeline = timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, versionId);
        var docs = docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, versionId);
        var evidences = evidenceRepo.findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(caseId, versionId);
        var edges = edgeRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, versionId);
        var hypotheses = hypothesisRepo.findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(caseId, versionId);
        var chapters = chapterRepo.findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(caseId, versionId);
        var chapterDocs = chapterDocRepo.findByCaseIdAndVersionIdOrderByUnlockOrderAscIdAsc(caseId, versionId);
        var questions = questionRepo.findByCaseIdAndVersionIdOrderByQuestionCodeAsc(caseId, versionId);
        var endings = endingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(caseId, versionId);
        var endingConditions = endingConditionRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, versionId);

        // 1. Historical attribution
        if (dc.getContentType() == ContentType.HISTORICAL_INSPIRATION
                && sourceRepo.findByCaseIdAndVersionIdOrderByCreatedAtAsc(caseId, versionId).isEmpty()) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.CRITICAL, "HISTORICAL_SOURCE",
                    dc.getCaseCode(), "Vụ án Historical Inspiration thiếu nguồn tham khảo công khai.",
                    "Thêm ít nhất 1 nguồn tham khảo công khai kèm URL và tác giả."));
        }

        // 2. Characters & Suspects
        long suspectCount = characters.stream()
                .filter(c -> c.getRoleType() == CaseCharacter.CharacterRoleType.SUSPECT)
                .count();
        if (characters.size() < 3 || suspectCount < 2) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.CRITICAL, "CHARACTERS",
                    "case_characters", "Cần tối thiểu 3 nhân vật và ít nhất 2 nghi phạm.",
                    "Bổ sung nhân vật/nghi phạm trong Character Editor."));
        }
        if (relationships.isEmpty()) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.MEDIUM, "RELATIONSHIPS",
                    "case_relationships", "Chưa có quan hệ nào giữa các nhân vật.",
                    "Thêm quan hệ để tạo chiều sâu điều tra."));
        }

        // 3. Timeline structure
        if (timeline.size() < 3) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.HIGH, "TIMELINE",
                    "case_timelines", "Timeline cần tối thiểu 3 mốc sự kiện để người chơi suy luận.",
                    "Bổ sung các mốc thời gian vào Timeline Editor."));
        }

        // 4. Documents, Evidence & Chapter dependencies
        if (docs.size() < 3 || evidences.size() < 3) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.CRITICAL, "EVIDENCE",
                    "case_documents", "Cần tối thiểu 3 tài liệu và 3 bằng chứng có mục đích rõ ràng.",
                    "Tạo thêm tài liệu và trích xuất bằng chứng."));
        }

        if (chapters.isEmpty()) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.CRITICAL, "CHAPTERS",
                    "case_chapters", "Vụ án chưa có chặng điều tra nào.",
                    "Tạo ít nhất 1 chặng trong Gameplay Editor."));
        } else {
            Set<String> attachedDocCodes = new HashSet<>();
            for (var ch : chapters) {
                var docsInChapter = chapterDocs.stream()
                        .filter(cd -> cd.getChapterCode().equalsIgnoreCase(ch.getChapterCode()))
                        .toList();
                if (docsInChapter.isEmpty()) {
                    issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.HIGH, "CHAPTER_DEPENDENCIES",
                            ch.getChapterCode(), "Chặng " + ch.getChapterCode() + " chưa được gắn tài liệu nào.",
                            "Gắn ít nhất 1 tài liệu vào chặng."));
                }
                docsInChapter.forEach(cd -> attachedDocCodes.add(cd.getDocCode().toUpperCase(Locale.ROOT)));
            }
            for (var doc : docs) {
                if (doc.isPublicVisible() && !attachedDocCodes.contains(doc.getDocCode().toUpperCase(Locale.ROOT))) {
                    issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.HIGH, "UNREACHABLE_DOCUMENT",
                            doc.getDocCode(), "Tài liệu công khai " + doc.getDocCode() + " chưa được gắn vào chặng nào.",
                            "Gắn " + doc.getDocCode() + " vào một chặng để người chơi có thể tiếp cận."));
                }
            }
        }

        if (questions.isEmpty()) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.HIGH, "QUESTIONS",
                    "case_questions", "Chưa có câu hỏi suy luận nào cho người chơi.",
                    "Thêm câu hỏi cho từng chặng."));
        }

        // 5. Hypotheses & Evidence Graph
        if (hypotheses.size() < 2) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.HIGH, "HYPOTHESES",
                    "case_hypotheses", "Cần tối thiểu 2 giả thuyết cạnh tranh để tránh suy luận một chiều.",
                    "Thêm giả thuyết cạnh tranh trong Story Builder."));
        }
        Set<String> nodesWithEdges = new HashSet<>();
        for (var e : edges) {
            nodesWithEdges.add(e.getSourceNodeType() + ":" + e.getSourceNodeCode());
            nodesWithEdges.add(e.getTargetNodeType() + ":" + e.getTargetNodeCode());
        }
        for (var h : hypotheses) {
            if (!nodesWithEdges.contains("HYPOTHESIS:" + h.getHypothesisCode())) {
                issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.HIGH, "HYPOTHESIS_EVIDENCE",
                        h.getHypothesisCode(), "Giả thuyết " + h.getHypothesisCode() + " chưa có bằng chứng liên kết trên Evidence Graph.",
                        "Tạo liên kết SUPPORTS hoặc REFUTES tới " + h.getHypothesisCode() + "."));
            }
        }

        // 6. Endings & Ending Conditions
        long trueSolveCount = endings.stream()
                .filter(e -> e.getEndingTier() == CaseEnding.EndingTier.TRUE_SOLVE)
                .count();
        if (endings.size() < 2 || trueSolveCount < 1) {
            issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.CRITICAL, "ENDINGS",
                    "case_endings", "Cần tối thiểu 2 Ending và ít nhất 1 Ending TRUE_SOLVE.",
                    "Bổ sung Ending trong Ending Editor."));
        }
        for (var end : endings) {
            boolean hasCond = endingConditions.stream()
                    .anyMatch(c -> c.getEndingCode().equalsIgnoreCase(end.getEndingCode()));
            if (!hasCond) {
                issues.add(new IssueDraft("STRUCTURAL_VALIDATOR", IssueSeverity.CRITICAL, "ENDING_CONDITIONS",
                        end.getEndingCode(), "Ending " + end.getEndingCode() + " chưa có điều kiện kích hoạt.",
                        "Thêm CaseEndingCondition cho " + end.getEndingCode() + "."));
            }
        }

        // 7. Public / Sealed Separation & Security Check
        boolean securityPassed = true;
        var sealedSummary = sealedVaultService.getNonSpoilerSummary(caseId, versionId);
        if (!sealedSummary.hasSolution() || !sealedSummary.hasMasterTimeline()
                || !sealedSummary.hasEvidenceAnswers() || sealedSummary.endingConditionCount() < 1) {
            securityPassed = false;
            issues.add(new IssueDraft("SECURITY_VALIDATOR", IssueSeverity.CRITICAL, "SEALED_VAULT_MISSING",
                    "sealed_vault", "Thiếu dữ liệu đáp án được niêm phong trong Sealed Vault (Solution / MasterTimeline / Answers / EndingConditions).",
                    "Chạy AI Production hoặc nhờ Custodian niêm phong đáp án vào Sealed Vault."));
        }

        List<String> publicTexts = new ArrayList<>();
        publicTexts.add(dc.getPublicDescription());
        docs.forEach(d -> publicTexts.add(d.getTitle() + " " + d.getContentBody()));
        endings.forEach(e -> publicTexts.add(e.getTitle() + " " + e.getPublicSummary()));
        for (String text : publicTexts) {
            if (text != null && (text.contains("trueScenario") || text.contains("culpritCharCode") || text.contains("sealedRuleAndEpilogue"))) {
                securityPassed = false;
                issues.add(new IssueDraft("SECURITY_VALIDATOR", IssueSeverity.CRITICAL, "SPOILER_LEAK",
                        "public_content", "Phát hiện từ khóa trường bí mật bị rò rỉ trong nội dung công khai.",
                        "Xóa ngay nội dung rò rỉ khỏi bảng công khai."));
                break;
            }
        }

        boolean structuralPassed = issues.stream()
                .filter(i -> !"SECURITY_VALIDATOR".equals(i.agentRole()))
                .noneMatch(i -> i.severity() == IssueSeverity.CRITICAL || i.severity() == IssueSeverity.HIGH);

        return new StructuralResult(structuralPassed, securityPassed, issues);
    }
}
