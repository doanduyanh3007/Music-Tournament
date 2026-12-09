package com.example.musictournament.detective.gameplay;

import com.example.musictournament.detective.cases.CaseVersionGuardService;
import com.example.musictournament.detective.cases.DetectiveCase;
import com.example.musictournament.detective.cases.DetectiveCaseRepository;
import com.example.musictournament.detective.cases.VersionContentCloner;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.evidence.CaseDocumentRepository;
import com.example.musictournament.detective.gameplay.CaseChallenge.ChallengeType;
import com.example.musictournament.detective.gameplay.CaseEnding.EndingTier;
import com.example.musictournament.detective.gameplay.CaseQuestion.QuestionType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class GameplayService implements VersionContentCloner {

    private final CaseChapterRepository chapterRepo;
    private final CaseChapterDocumentRepository chapterDocRepo;
    private final CaseQuestionRepository questionRepo;
    private final CaseChallengeRepository challengeRepo;
    private final CaseEndingRepository endingRepo;
    private final CaseEndingConditionRepository conditionRepo;
    private final CaseDocumentRepository docRepo;
    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionGuardService versionGuard;
    private final CaseAuditService auditService;

    public GameplayService(
            CaseChapterRepository chapterRepo,
            CaseChapterDocumentRepository chapterDocRepo,
            CaseQuestionRepository questionRepo,
            CaseChallengeRepository challengeRepo,
            CaseEndingRepository endingRepo,
            CaseEndingConditionRepository conditionRepo,
            CaseDocumentRepository docRepo,
            DetectiveCaseRepository caseRepo,
            CaseVersionGuardService versionGuard,
            CaseAuditService auditService
    ) {
        this.chapterRepo = chapterRepo;
        this.chapterDocRepo = chapterDocRepo;
        this.questionRepo = questionRepo;
        this.challengeRepo = challengeRepo;
        this.endingRepo = endingRepo;
        this.conditionRepo = conditionRepo;
        this.docRepo = docRepo;
        this.caseRepo = caseRepo;
        this.versionGuard = versionGuard;
        this.auditService = auditService;
    }

    public record ChapterUpsertRequest(
            @Size(max = 40) String chapterCode,
            @Min(1) Integer chapterOrder,
            @NotBlank(message = "Tên chặng không được để trống") @Size(max = 180) String title,
            @NotBlank(message = "Nội dung mở đầu chặng không được để trống") String briefing,
            String unlockConditionJson
    ) {}

    public record ChapterDocAttachRequest(
            @NotBlank String docCode,
            @Min(1) Integer unlockOrder
    ) {}

    public record QuestionCreateRequest(
            @NotBlank String chapterCode,
            @Size(max = 40) String questionCode,
            @NotBlank(message = "Nội dung câu hỏi không được để trống") String prompt,
            @NotNull QuestionType questionType,
            String optionsJson,
            @Min(1) Integer maxPoints
    ) {}

    public record ChallengeCreateRequest(
            @NotBlank String chapterCode,
            @Size(max = 40) String challengeCode,
            @NotBlank(message = "Tên thử thách không được để trống") @Size(max = 180) String title,
            @NotNull ChallengeType challengeType,
            String configJson
    ) {}

    public record EndingUpsertRequest(
            @Size(max = 40) String endingCode,
            @NotBlank(message = "Tên Ending không được để trống") @Size(max = 180) String title,
            @NotNull EndingTier endingTier,
            @NotBlank(message = "Mô tả công khai không được để trống") String publicSummary
    ) {}

    public record EndingConditionCreateRequest(
            @NotBlank String endingCode,
            @Size(max = 40) String conditionCode,
            @NotBlank @Size(max = 60) String conditionType,
            @NotBlank @Size(max = 300) String publicRuleDescription,
            String ruleExpressionJson
    ) {}

    public record ChapterDocDto(Long id, String chapterCode, String docCode, int unlockOrder) {}
    public record ChapterDto(Long id, Long caseId, Long versionId, String chapterCode, int chapterOrder,
                             String title, String briefing, String unlockConditionJson, Instant createdAt) {}
    public record QuestionDto(Long id, String chapterCode, String questionCode, String prompt,
                              QuestionType questionType, String optionsJson, int maxPoints) {}
    public record ChallengeDto(Long id, String chapterCode, String challengeCode, String title,
                               ChallengeType challengeType, String configJson) {}
    public record EndingDto(Long id, String endingCode, String title, EndingTier endingTier, String publicSummary) {}
    public record EndingConditionDto(Long id, String endingCode, String conditionCode, String conditionType,
                                     String publicRuleDescription, String ruleExpressionJson) {}

    public record GameplayOverviewDto(
            Long caseId,
            Long versionId,
            List<ChapterDto> chapters,
            List<ChapterDocDto> chapterDocuments,
            List<QuestionDto> questions,
            List<ChallengeDto> challenges,
            List<EndingDto> endings,
            List<EndingConditionDto> endingConditions
    ) {}

    @Transactional(readOnly = true)
    public GameplayOverviewDto getGameplayOverview(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        return new GameplayOverviewDto(
                caseId,
                verId,
                chapterRepo.findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(caseId, verId).stream().map(this::toChapterDto).toList(),
                chapterDocRepo.findByCaseIdAndVersionIdOrderByUnlockOrderAscIdAsc(caseId, verId).stream().map(this::toChapterDocDto).toList(),
                questionRepo.findByCaseIdAndVersionIdOrderByQuestionCodeAsc(caseId, verId).stream().map(this::toQuestionDto).toList(),
                challengeRepo.findByCaseIdAndVersionIdOrderByChallengeCodeAsc(caseId, verId).stream().map(this::toChallengeDto).toList(),
                endingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(caseId, verId).stream().map(this::toEndingDto).toList(),
                conditionRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, verId).stream().map(this::toConditionDto).toList()
        );
    }

    @Transactional
    public ChapterDto createChapter(Long caseId, Long versionId, ChapterUpsertRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String code = resolveCode(req.chapterCode(), "CH-",
                chapterRepo.findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(caseId, verId).size() + 1,
                c -> chapterRepo.existsByCaseIdAndVersionIdAndChapterCodeIgnoreCase(caseId, verId, c));

        CaseChapter ch = new CaseChapter();
        ch.setCaseId(caseId);
        ch.setVersionId(verId);
        ch.setChapterCode(code);
        ch.setChapterOrder(req.chapterOrder() != null ? req.chapterOrder()
                : chapterRepo.findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(caseId, verId).size() + 1);
        ch.setTitle(req.title().trim());
        ch.setBriefing(req.briefing().trim());
        ch.setUnlockConditionJson(req.unlockConditionJson());
        ch = chapterRepo.save(ch);

        syncCounts(ctx.detectiveCase(), verId);
        auditService.record(caseId, verId, "CHAPTER_CREATED", "case_chapters", Map.of("chapterCode", code), false);
        return toChapterDto(ch);
    }

    @Transactional
    public ChapterDto updateChapter(Long caseId, Long chapterId, ChapterUpsertRequest req) {
        CaseChapter ch = chapterRepo.findById(chapterId)
                .filter(c -> c.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chặng #" + chapterId));
        versionGuard.requireEditableVersion(caseId, ch.getVersionId());
        if (req.chapterOrder() != null) ch.setChapterOrder(req.chapterOrder());
        ch.setTitle(req.title().trim());
        ch.setBriefing(req.briefing().trim());
        ch.setUnlockConditionJson(req.unlockConditionJson());
        ch = chapterRepo.save(ch);
        return toChapterDto(ch);
    }

    @Transactional
    public void deleteChapter(Long caseId, Long chapterId) {
        CaseChapter ch = chapterRepo.findById(chapterId)
                .filter(c -> c.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chặng #" + chapterId));
        var ctx = versionGuard.requireEditableVersion(caseId, ch.getVersionId());
        Long verId = ch.getVersionId();
        String code = ch.getChapterCode();

        chapterDocRepo.deleteAll(chapterDocRepo.findByCaseIdAndVersionIdAndChapterCodeIgnoreCaseOrderByUnlockOrderAscIdAsc(caseId, verId, code));
        chapterRepo.delete(ch);
        syncCounts(ctx.detectiveCase(), verId);
    }

    @Transactional
    public ChapterDocDto attachDocument(Long caseId, String chapterCode, Long versionId, ChapterDocAttachRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String chCode = chapterCode.trim().toUpperCase(Locale.ROOT);
        String docCode = req.docCode().trim().toUpperCase(Locale.ROOT);

        if (!chapterRepo.existsByCaseIdAndVersionIdAndChapterCodeIgnoreCase(caseId, verId, chCode)) {
            throw new IllegalArgumentException("Chặng '" + chCode + "' không tồn tại.");
        }
        if (!docRepo.existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(caseId, verId, docCode)) {
            throw new IllegalArgumentException("Tài liệu '" + docCode + "' không tồn tại.");
        }
        if (chapterDocRepo.existsByCaseIdAndVersionIdAndChapterCodeIgnoreCaseAndDocCodeIgnoreCase(caseId, verId, chCode, docCode)) {
            throw new IllegalArgumentException("Tài liệu '" + docCode + "' đã được gắn vào chặng " + chCode);
        }

        CaseChapterDocument cd = new CaseChapterDocument();
        cd.setCaseId(caseId);
        cd.setVersionId(verId);
        cd.setChapterCode(chCode);
        cd.setDocCode(docCode);
        cd.setUnlockOrder(req.unlockOrder() != null ? req.unlockOrder()
                : chapterDocRepo.findByCaseIdAndVersionIdAndChapterCodeIgnoreCaseOrderByUnlockOrderAscIdAsc(caseId, verId, chCode).size() + 1);
        cd = chapterDocRepo.save(cd);
        return toChapterDocDto(cd);
    }

    @Transactional
    public void detachDocument(Long caseId, Long chapterDocId) {
        CaseChapterDocument cd = chapterDocRepo.findById(chapterDocId)
                .filter(d -> d.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy liên kết tài liệu chặng."));
        versionGuard.requireEditableVersion(caseId, cd.getVersionId());
        chapterDocRepo.delete(cd);
    }

    @Transactional
    public QuestionDto createQuestion(Long caseId, Long versionId, QuestionCreateRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String chCode = req.chapterCode().trim().toUpperCase(Locale.ROOT);
        if (!chapterRepo.existsByCaseIdAndVersionIdAndChapterCodeIgnoreCase(caseId, verId, chCode)) {
            throw new IllegalArgumentException("Chặng '" + chCode + "' không tồn tại.");
        }
        String code = resolveCode(req.questionCode(), "QST-",
                questionRepo.findByCaseIdAndVersionIdOrderByQuestionCodeAsc(caseId, verId).size() + 1,
                c -> questionRepo.existsByCaseIdAndVersionIdAndQuestionCodeIgnoreCase(caseId, verId, c));

        CaseQuestion q = new CaseQuestion();
        q.setCaseId(caseId);
        q.setVersionId(verId);
        q.setChapterCode(chCode);
        q.setQuestionCode(code);
        q.setPrompt(req.prompt().trim());
        q.setQuestionType(req.questionType());
        q.setOptionsJson(req.optionsJson());
        q.setMaxPoints(req.maxPoints() != null ? req.maxPoints() : 10);
        q = questionRepo.save(q);
        return toQuestionDto(q);
    }

    @Transactional
    public void deleteQuestion(Long caseId, Long questionId) {
        CaseQuestion q = questionRepo.findById(questionId)
                .filter(item -> item.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy câu hỏi #" + questionId));
        versionGuard.requireEditableVersion(caseId, q.getVersionId());
        questionRepo.delete(q);
    }

    @Transactional
    public ChallengeDto createChallenge(Long caseId, Long versionId, ChallengeCreateRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String chCode = req.chapterCode().trim().toUpperCase(Locale.ROOT);
        if (!chapterRepo.existsByCaseIdAndVersionIdAndChapterCodeIgnoreCase(caseId, verId, chCode)) {
            throw new IllegalArgumentException("Chặng '" + chCode + "' không tồn tại.");
        }
        String code = resolveCode(req.challengeCode(), "CHL-",
                challengeRepo.findByCaseIdAndVersionIdOrderByChallengeCodeAsc(caseId, verId).size() + 1,
                c -> challengeRepo.existsByCaseIdAndVersionIdAndChallengeCodeIgnoreCase(caseId, verId, c));

        CaseChallenge ch = new CaseChallenge();
        ch.setCaseId(caseId);
        ch.setVersionId(verId);
        ch.setChapterCode(chCode);
        ch.setChallengeCode(code);
        ch.setTitle(req.title().trim());
        ch.setChallengeType(req.challengeType());
        ch.setConfigJson(req.configJson());
        ch = challengeRepo.save(ch);
        return toChallengeDto(ch);
    }

    @Transactional
    public void deleteChallenge(Long caseId, Long challengeId) {
        CaseChallenge ch = challengeRepo.findById(challengeId)
                .filter(item -> item.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy thử thách #" + challengeId));
        versionGuard.requireEditableVersion(caseId, ch.getVersionId());
        challengeRepo.delete(ch);
    }

    @Transactional
    public EndingDto createEnding(Long caseId, Long versionId, EndingUpsertRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String code = resolveCode(req.endingCode(), "END-",
                endingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(caseId, verId).size() + 1,
                c -> endingRepo.existsByCaseIdAndVersionIdAndEndingCodeIgnoreCase(caseId, verId, c));

        CaseEnding end = new CaseEnding();
        end.setCaseId(caseId);
        end.setVersionId(verId);
        end.setEndingCode(code);
        end.setTitle(req.title().trim());
        end.setEndingTier(req.endingTier());
        end.setPublicSummary(req.publicSummary().trim());
        end = endingRepo.save(end);

        syncCounts(ctx.detectiveCase(), verId);
        auditService.record(caseId, verId, "ENDING_CREATED", "case_endings", Map.of("endingCode", code), false);
        return toEndingDto(end);
    }

    @Transactional
    public void deleteEnding(Long caseId, Long endingId) {
        CaseEnding end = endingRepo.findById(endingId)
                .filter(e -> e.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ending #" + endingId));
        var ctx = versionGuard.requireEditableVersion(caseId, end.getVersionId());
        Long verId = end.getVersionId();

        List<CaseEndingCondition> linked = conditionRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, verId).stream()
                .filter(c -> c.getEndingCode().equalsIgnoreCase(end.getEndingCode()))
                .toList();
        conditionRepo.deleteAll(linked);
        endingRepo.delete(end);
        syncCounts(ctx.detectiveCase(), verId);
    }

    @Transactional
    public EndingConditionDto createEndingCondition(Long caseId, Long versionId, EndingConditionCreateRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String endingCode = req.endingCode().trim().toUpperCase(Locale.ROOT);
        if (!endingRepo.existsByCaseIdAndVersionIdAndEndingCodeIgnoreCase(caseId, verId, endingCode)) {
            throw new IllegalArgumentException("Ending '" + endingCode + "' không tồn tại ở phiên bản này.");
        }
        String code = resolveCode(req.conditionCode(), "COND-",
                conditionRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, verId).size() + 1,
                c -> conditionRepo.existsByCaseIdAndVersionIdAndConditionCodeIgnoreCase(caseId, verId, c));

        CaseEndingCondition cond = new CaseEndingCondition();
        cond.setCaseId(caseId);
        cond.setVersionId(verId);
        cond.setEndingCode(endingCode);
        cond.setConditionCode(code);
        cond.setConditionType(req.conditionType().trim().toUpperCase(Locale.ROOT));
        cond.setPublicRuleDescription(req.publicRuleDescription().trim());
        cond.setRuleExpressionJson(req.ruleExpressionJson());
        cond = conditionRepo.save(cond);
        return toConditionDto(cond);
    }

    @Transactional
    public void deleteEndingCondition(Long caseId, Long condId) {
        CaseEndingCondition cond = conditionRepo.findById(condId)
                .filter(c -> c.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy điều kiện #" + condId));
        versionGuard.requireEditableVersion(caseId, cond.getVersionId());
        conditionRepo.delete(cond);
    }

    @Override
    @Transactional
    public void cloneVersionContent(Long caseId, Long sourceVersionId, Long targetVersionId) {
        for (CaseChapter ch : chapterRepo.findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(caseId, sourceVersionId)) {
            CaseChapter copy = new CaseChapter();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setChapterCode(ch.getChapterCode());
            copy.setChapterOrder(ch.getChapterOrder());
            copy.setTitle(ch.getTitle());
            copy.setBriefing(ch.getBriefing());
            copy.setUnlockConditionJson(ch.getUnlockConditionJson());
            chapterRepo.save(copy);
        }
        for (CaseChapterDocument cd : chapterDocRepo.findByCaseIdAndVersionIdOrderByUnlockOrderAscIdAsc(caseId, sourceVersionId)) {
            CaseChapterDocument copy = new CaseChapterDocument();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setChapterCode(cd.getChapterCode());
            copy.setDocCode(cd.getDocCode());
            copy.setUnlockOrder(cd.getUnlockOrder());
            chapterDocRepo.save(copy);
        }
        for (CaseQuestion q : questionRepo.findByCaseIdAndVersionIdOrderByQuestionCodeAsc(caseId, sourceVersionId)) {
            CaseQuestion copy = new CaseQuestion();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setChapterCode(q.getChapterCode());
            copy.setQuestionCode(q.getQuestionCode());
            copy.setPrompt(q.getPrompt());
            copy.setQuestionType(q.getQuestionType());
            copy.setOptionsJson(q.getOptionsJson());
            copy.setMaxPoints(q.getMaxPoints());
            questionRepo.save(copy);
        }
        for (CaseChallenge ch : challengeRepo.findByCaseIdAndVersionIdOrderByChallengeCodeAsc(caseId, sourceVersionId)) {
            CaseChallenge copy = new CaseChallenge();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setChapterCode(ch.getChapterCode());
            copy.setChallengeCode(ch.getChallengeCode());
            copy.setTitle(ch.getTitle());
            copy.setChallengeType(ch.getChallengeType());
            copy.setConfigJson(ch.getConfigJson());
            challengeRepo.save(copy);
        }
        for (CaseEnding end : endingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(caseId, sourceVersionId)) {
            CaseEnding copy = new CaseEnding();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setEndingCode(end.getEndingCode());
            copy.setTitle(end.getTitle());
            copy.setEndingTier(end.getEndingTier());
            copy.setPublicSummary(end.getPublicSummary());
            endingRepo.save(copy);
        }
        for (CaseEndingCondition cond : conditionRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, sourceVersionId)) {
            CaseEndingCondition copy = new CaseEndingCondition();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setEndingCode(cond.getEndingCode());
            copy.setConditionCode(cond.getConditionCode());
            copy.setConditionType(cond.getConditionType());
            copy.setPublicRuleDescription(cond.getPublicRuleDescription());
            copy.setRuleExpressionJson(cond.getRuleExpressionJson());
            conditionRepo.save(copy);
        }
    }

    private void syncCounts(DetectiveCase detectiveCase, Long versionId) {
        if (!versionId.equals(detectiveCase.getCurrentVersionId())) return;
        int chapters = chapterRepo.findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(detectiveCase.getId(), versionId).size();
        int endings = endingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(detectiveCase.getId(), versionId).size();
        if (chapters > 0) detectiveCase.setChapterCount(chapters);
        if (endings > 0) detectiveCase.setEndingCount(endings);
        caseRepo.save(detectiveCase);
    }

    private String resolveCode(String requested, String prefix, int startSeq, java.util.function.Predicate<String> existsFn) {
        if (requested != null && !requested.isBlank()) {
            String clean = requested.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
            if (clean.length() < 2) throw new IllegalArgumentException("Mã phải có ít nhất 2 ký tự.");
            if (existsFn.test(clean)) throw new IllegalArgumentException("Mã '" + clean + "' đã tồn tại.");
            return clean;
        }
        int seq = startSeq;
        String candidate = String.format("%s%02d", prefix, seq);
        while (existsFn.test(candidate)) {
            seq++;
            candidate = String.format("%s%02d", prefix, seq);
        }
        return candidate;
    }

    private ChapterDto toChapterDto(CaseChapter c) {
        return new ChapterDto(c.getId(), c.getCaseId(), c.getVersionId(), c.getChapterCode(),
                c.getChapterOrder(), c.getTitle(), c.getBriefing(), c.getUnlockConditionJson(), c.getCreatedAt());
    }

    private ChapterDocDto toChapterDocDto(CaseChapterDocument d) {
        return new ChapterDocDto(d.getId(), d.getChapterCode(), d.getDocCode(), d.getUnlockOrder());
    }

    private QuestionDto toQuestionDto(CaseQuestion q) {
        return new QuestionDto(q.getId(), q.getChapterCode(), q.getQuestionCode(), q.getPrompt(),
                q.getQuestionType(), q.getOptionsJson(), q.getMaxPoints());
    }

    private ChallengeDto toChallengeDto(CaseChallenge c) {
        return new ChallengeDto(c.getId(), c.getChapterCode(), c.getChallengeCode(), c.getTitle(),
                c.getChallengeType(), c.getConfigJson());
    }

    private EndingDto toEndingDto(CaseEnding e) {
        return new EndingDto(e.getId(), e.getEndingCode(), e.getTitle(), e.getEndingTier(), e.getPublicSummary());
    }

    private EndingConditionDto toConditionDto(CaseEndingCondition c) {
        return new EndingConditionDto(c.getId(), c.getEndingCode(), c.getConditionCode(),
                c.getConditionType(), c.getPublicRuleDescription(), c.getRuleExpressionJson());
    }
}
