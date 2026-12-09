package com.example.musictournament.detective.multiplayer;

import com.example.musictournament.detective.multiplayer.DetectiveMultiplayerService.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/detective")
public class DetectiveMultiplayerController {

    private final DetectiveMultiplayerService multiplayerService;

    public DetectiveMultiplayerController(DetectiveMultiplayerService multiplayerService) {
        this.multiplayerService = multiplayerService;
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomStateDto createRoom(@Valid @RequestBody CreateRoomRequest req) {
        return multiplayerService.createRoom(req);
    }

    @PostMapping("/rooms/{id}/join")
    public RoomStateDto joinRoom(@PathVariable String id, @Valid @RequestBody JoinRoomRequest req) {
        return multiplayerService.joinRoom(id, req);
    }

    @GetMapping("/rooms/{id}")
    public RoomStateDto getRoomState(
            @PathVariable String id,
            @RequestParam(defaultValue = "") String playerKey
    ) {
        return multiplayerService.getRoomState(id, playerKey);
    }

    @PostMapping("/rooms/{id}/advance-chapter")
    public RoomStateDto advanceChapter(
            @PathVariable String id,
            @RequestParam String playerKey
    ) {
        return multiplayerService.advanceChapter(id, playerKey);
    }

    @PostMapping("/highlights")
    @ResponseStatus(HttpStatus.CREATED)
    public HighlightDto addHighlight(@Valid @RequestBody CreateHighlightRequest req) {
        return multiplayerService.addHighlight(req);
    }

    @PostMapping("/team-notes")
    @ResponseStatus(HttpStatus.CREATED)
    public TeamNoteDto addTeamNote(@Valid @RequestBody CreateTeamNoteRequest req) {
        return multiplayerService.addTeamNote(req);
    }

    @PostMapping("/team-decisions")
    public TeamDecisionDto submitOrAgreeDecision(@Valid @RequestBody TeamDecisionRequest req) {
        return multiplayerService.submitOrAgreeDecision(req);
    }

    @PostMapping("/confrontations/submit")
    public ConfrontationResultDto submitConfrontation(@Valid @RequestBody SubmitConfrontationRequest req) {
        return multiplayerService.submitConfrontation(req);
    }
}
