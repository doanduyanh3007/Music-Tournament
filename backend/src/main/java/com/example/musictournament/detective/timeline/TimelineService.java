package com.example.musictournament.detective.timeline;

import com.example.musictournament.detective.cases.CaseVersionGuardService;
import com.example.musictournament.detective.cases.VersionContentCloner;
import com.example.musictournament.detective.common.CaseAuditService;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
public class TimelineService implements VersionContentCloner {

    private final CaseTimelineEventRepository timelineRepo;
    private final CaseVersionGuardService versionGuard;
    private final CaseAuditService auditService;

    public TimelineService(
            CaseTimelineEventRepository timelineRepo,
            CaseVersionGuardService versionGuard,
            CaseAuditService auditService
    ) {
        this.timelineRepo = timelineRepo;
        this.versionGuard = versionGuard;
        this.auditService = auditService;
    }

    public record TimelineUpsertRequest(
            @Size(max = 40) String eventCode,
            @Min(1) Integer sequenceOrder,
            @NotBlank(message = "Nhãn thời gian không được để trống") @Size(max = 80) String timeLabel,
            Instant eventTime,
            @NotBlank(message = "Tiêu đề sự kiện không được để trống") @Size(max = 180) String title,
            @NotBlank(message = "Mô tả sự kiện không được để trống") String description,
            @Size(max = 40) String sourceDocCode,
            @Size(max = 250) String involvedCharCodes,
            boolean disputed
    ) {}

    public record TimelineEventDto(
            Long id,
            Long caseId,
            Long versionId,
            String eventCode,
            int sequenceOrder,
            String timeLabel,
            Instant eventTime,
            String title,
            String description,
            String sourceDocCode,
            String involvedCharCodes,
            boolean disputed,
            Instant createdAt
    ) {}

    @Transactional(readOnly = true)
    public List<TimelineEventDto> listEvents(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        return timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, ctx.version().getId())
                .stream().map(this::toDto).toList();
    }

    @Transactional
    public TimelineEventDto createEvent(Long caseId, Long versionId, TimelineUpsertRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String code = resolveCode(caseId, verId, req.eventCode());

        CaseTimelineEvent ev = new CaseTimelineEvent();
        ev.setCaseId(caseId);
        ev.setVersionId(verId);
        ev.setEventCode(code);
        applyFields(ev, req, timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, verId).size() + 1);
        ev = timelineRepo.save(ev);

        auditService.record(caseId, verId, "TIMELINE_EVENT_CREATED", "case_timelines",
                Map.of("eventCode", code), false);
        return toDto(ev);
    }

    @Transactional
    public TimelineEventDto updateEvent(Long caseId, Long eventId, TimelineUpsertRequest req) {
        CaseTimelineEvent ev = timelineRepo.findById(eventId)
                .filter(e -> e.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sự kiện #" + eventId));
        versionGuard.requireEditableVersion(caseId, ev.getVersionId());
        applyFields(ev, req, ev.getSequenceOrder());
        ev = timelineRepo.save(ev);

        auditService.record(caseId, ev.getVersionId(), "TIMELINE_EVENT_UPDATED", "case_timelines",
                Map.of("eventCode", ev.getEventCode()), false);
        return toDto(ev);
    }

    @Transactional
    public void deleteEvent(Long caseId, Long eventId) {
        CaseTimelineEvent ev = timelineRepo.findById(eventId)
                .filter(e -> e.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sự kiện #" + eventId));
        versionGuard.requireEditableVersion(caseId, ev.getVersionId());
        timelineRepo.delete(ev);
        auditService.record(caseId, ev.getVersionId(), "TIMELINE_EVENT_DELETED", "case_timelines",
                Map.of("eventCode", ev.getEventCode()), false);
    }

    @Override
    @Transactional
    public void cloneVersionContent(Long caseId, Long sourceVersionId, Long targetVersionId) {
        for (CaseTimelineEvent src : timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, sourceVersionId)) {
            CaseTimelineEvent copy = new CaseTimelineEvent();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setEventCode(src.getEventCode());
            copy.setSequenceOrder(src.getSequenceOrder());
            copy.setTimeLabel(src.getTimeLabel());
            copy.setEventTime(src.getEventTime());
            copy.setTitle(src.getTitle());
            copy.setDescription(src.getDescription());
            copy.setSourceDocCode(src.getSourceDocCode());
            copy.setInvolvedCharCodes(src.getInvolvedCharCodes());
            copy.setDisputed(src.isDisputed());
            timelineRepo.save(copy);
        }
    }

    private void applyFields(CaseTimelineEvent ev, TimelineUpsertRequest req, int fallbackOrder) {
        ev.setSequenceOrder(req.sequenceOrder() != null ? req.sequenceOrder() : fallbackOrder);
        ev.setTimeLabel(req.timeLabel().trim());
        ev.setEventTime(req.eventTime());
        ev.setTitle(req.title().trim());
        ev.setDescription(req.description().trim());
        ev.setSourceDocCode(req.sourceDocCode() != null && !req.sourceDocCode().isBlank()
                ? req.sourceDocCode().trim().toUpperCase(Locale.ROOT) : null);
        ev.setInvolvedCharCodes(req.involvedCharCodes() != null ? req.involvedCharCodes().trim() : null);
        ev.setDisputed(req.disputed());
    }

    private String resolveCode(Long caseId, Long versionId, String requested) {
        if (requested != null && !requested.isBlank()) {
            String clean = requested.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
            if (clean.length() < 2) {
                throw new IllegalArgumentException("Mã sự kiện phải có ít nhất 2 ký tự.");
            }
            if (timelineRepo.existsByCaseIdAndVersionIdAndEventCodeIgnoreCase(caseId, versionId, clean)) {
                throw new IllegalArgumentException("Mã sự kiện '" + clean + "' đã tồn tại.");
            }
            return clean;
        }
        int seq = timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, versionId).size() + 1;
        String candidate = String.format("EVT-%02d", seq);
        while (timelineRepo.existsByCaseIdAndVersionIdAndEventCodeIgnoreCase(caseId, versionId, candidate)) {
            seq++;
            candidate = String.format("EVT-%02d", seq);
        }
        return candidate;
    }

    private TimelineEventDto toDto(CaseTimelineEvent e) {
        return new TimelineEventDto(e.getId(), e.getCaseId(), e.getVersionId(), e.getEventCode(),
                e.getSequenceOrder(), e.getTimeLabel(), e.getEventTime(), e.getTitle(), e.getDescription(),
                e.getSourceDocCode(), e.getInvolvedCharCodes(), e.isDisputed(), e.getCreatedAt());
    }
}
