package com.example.musictournament.detective.gameplay;

import com.example.musictournament.detective.gameplay.GameplayService.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/detective/admin/cases/{caseId}")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class GameplayController {

    private final GameplayService gameplayService;

    public GameplayController(GameplayService gameplayService) {
        this.gameplayService = gameplayService;
    }

    @GetMapping("/gameplay")
    public GameplayOverviewDto getOverview(@PathVariable Long caseId, @RequestParam(required = false) Long versionId) {
        return gameplayService.getGameplayOverview(caseId, versionId);
    }

    @PostMapping("/chapters")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ChapterDto createChapter(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody ChapterUpsertRequest req
    ) {
        return gameplayService.createChapter(caseId, versionId, req);
    }

    @PutMapping("/chapters/{chapterId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ChapterDto updateChapter(
            @PathVariable Long caseId,
            @PathVariable Long chapterId,
            @Valid @RequestBody ChapterUpsertRequest req
    ) {
        return gameplayService.updateChapter(caseId, chapterId, req);
    }

    @DeleteMapping("/chapters/{chapterId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteChapter(@PathVariable Long caseId, @PathVariable Long chapterId) {
        gameplayService.deleteChapter(caseId, chapterId);
    }

    @PostMapping("/chapters/{chapterCode}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ChapterDocDto attachDoc(
            @PathVariable Long caseId,
            @PathVariable String chapterCode,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody ChapterDocAttachRequest req
    ) {
        return gameplayService.attachDocument(caseId, chapterCode, versionId, req);
    }

    @DeleteMapping("/chapter-documents/{chapterDocId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void detachDoc(@PathVariable Long caseId, @PathVariable Long chapterDocId) {
        gameplayService.detachDocument(caseId, chapterDocId);
    }

    @PostMapping("/questions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public QuestionDto createQuestion(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody QuestionCreateRequest req
    ) {
        return gameplayService.createQuestion(caseId, versionId, req);
    }

    @DeleteMapping("/questions/{questionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteQuestion(@PathVariable Long caseId, @PathVariable Long questionId) {
        gameplayService.deleteQuestion(caseId, questionId);
    }

    @PostMapping("/challenges")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ChallengeDto createChallenge(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody ChallengeCreateRequest req
    ) {
        return gameplayService.createChallenge(caseId, versionId, req);
    }

    @DeleteMapping("/challenges/{challengeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteChallenge(@PathVariable Long caseId, @PathVariable Long challengeId) {
        gameplayService.deleteChallenge(caseId, challengeId);
    }

    @PostMapping("/endings")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public EndingDto createEnding(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody EndingUpsertRequest req
    ) {
        return gameplayService.createEnding(caseId, versionId, req);
    }

    @DeleteMapping("/endings/{endingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteEnding(@PathVariable Long caseId, @PathVariable Long endingId) {
        gameplayService.deleteEnding(caseId, endingId);
    }

    @PostMapping("/ending-conditions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public EndingConditionDto createEndingCondition(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody EndingConditionCreateRequest req
    ) {
        return gameplayService.createEndingCondition(caseId, versionId, req);
    }

    @DeleteMapping("/ending-conditions/{condId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteEndingCondition(@PathVariable Long caseId, @PathVariable Long condId) {
        gameplayService.deleteEndingCondition(caseId, condId);
    }
}
