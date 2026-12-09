package com.example.musictournament.detective.timeline;

import com.example.musictournament.detective.timeline.TimelineService.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin/cases/{caseId}/timelines")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class TimelineController {

    private final TimelineService timelineService;

    public TimelineController(TimelineService timelineService) {
        this.timelineService = timelineService;
    }

    @GetMapping
    public List<TimelineEventDto> listEvents(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId
    ) {
        return timelineService.listEvents(caseId, versionId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public TimelineEventDto createEvent(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody TimelineUpsertRequest req
    ) {
        return timelineService.createEvent(caseId, versionId, req);
    }

    @PutMapping("/{eventId}")
    @PreAuthorize("hasRole('ADMIN')")
    public TimelineEventDto updateEvent(
            @PathVariable Long caseId,
            @PathVariable Long eventId,
            @Valid @RequestBody TimelineUpsertRequest req
    ) {
        return timelineService.updateEvent(caseId, eventId, req);
    }

    @DeleteMapping("/{eventId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteEvent(@PathVariable Long caseId, @PathVariable Long eventId) {
        timelineService.deleteEvent(caseId, eventId);
    }
}
