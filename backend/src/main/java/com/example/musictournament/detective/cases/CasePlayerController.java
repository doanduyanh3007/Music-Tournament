package com.example.musictournament.detective.cases;

import com.example.musictournament.detective.cases.CaseDtos.PlayerCaseSummaryDto;
import com.example.musictournament.detective.cases.PlayerCaseQueryService.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective")
public class CasePlayerController {

    private final CaseService caseService;
    private final PlayerCaseQueryService playerQueryService;

    public CasePlayerController(CaseService caseService, PlayerCaseQueryService playerQueryService) {
        this.caseService = caseService;
        this.playerQueryService = playerQueryService;
    }

    @GetMapping("/cases")
    public List<PlayerCaseSummaryDto> listPublishedCases() {
        return caseService.listPublishedCasesForPlayers();
    }

    @GetMapping("/cases/{id}")
    public PlayerCaseDetailDto getPublishedCase(
            @PathVariable Long id,
            @RequestParam(required = false) Long versionId
    ) {
        return playerQueryService.getPublishedCaseDetail(id, versionId);
    }

    @GetMapping("/cases/{id}/chapters")
    public PlayerChapterPackageDto getPublishedChapters(
            @PathVariable Long id,
            @RequestParam(required = false) Long versionId
    ) {
        return playerQueryService.getPublishedChapters(id, versionId);
    }

    @GetMapping("/documents/{id}")
    public PlayerDocumentDto getPublishedDocument(@PathVariable Long id) {
        return playerQueryService.getPublishedDocument(id);
    }
}
