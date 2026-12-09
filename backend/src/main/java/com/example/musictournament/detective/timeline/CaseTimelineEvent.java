package com.example.musictournament.detective.timeline;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_timelines", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_timeline_event_code", columnNames = {"caseId", "versionId", "eventCode"})
})
public class CaseTimelineEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String eventCode;

    @Column(nullable = false)
    private int sequenceOrder = 1;

    @Column(nullable = false, length = 80)
    private String timeLabel;

    private Instant eventTime;

    @Column(nullable = false, length = 180)
    private String title;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String description;

    @Column(length = 40)
    private String sourceDocCode;

    @Column(length = 250)
    private String involvedCharCodes;

    @Column(nullable = false)
    private boolean disputed = false;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseTimelineEvent() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getEventCode() { return eventCode; }
    public void setEventCode(String eventCode) { this.eventCode = eventCode; }
    public int getSequenceOrder() { return sequenceOrder; }
    public void setSequenceOrder(int sequenceOrder) { this.sequenceOrder = sequenceOrder; }
    public String getTimeLabel() { return timeLabel; }
    public void setTimeLabel(String timeLabel) { this.timeLabel = timeLabel; }
    public Instant getEventTime() { return eventTime; }
    public void setEventTime(Instant eventTime) { this.eventTime = eventTime; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSourceDocCode() { return sourceDocCode; }
    public void setSourceDocCode(String sourceDocCode) { this.sourceDocCode = sourceDocCode; }
    public String getInvolvedCharCodes() { return involvedCharCodes; }
    public void setInvolvedCharCodes(String involvedCharCodes) { this.involvedCharCodes = involvedCharCodes; }
    public boolean isDisputed() { return disputed; }
    public void setDisputed(boolean disputed) { this.disputed = disputed; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
