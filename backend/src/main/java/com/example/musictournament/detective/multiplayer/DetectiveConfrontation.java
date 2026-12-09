package com.example.musictournament.detective.multiplayer;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "detective_confrontations", indexes = {
    @Index(name = "idx_confront_room", columnList = "roomId")
})
public class DetectiveConfrontation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long roomId;

    @Column(nullable = false, length = 40)
    private String accusedCharCode;

    @Column(length = 200)
    private String accompliceCharCodes;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String supportingEvidenceCodes;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String reasoningSummary;

    @Column(nullable = false, length = 80)
    private String submittedByName;

    @Column(nullable = false, length = 40)
    private String outcomeTier;

    @Column(nullable = false)
    private int teamScore;

    @Column(length = 40)
    private String endingCode;

    @Column(nullable = false)
    private Instant submittedAt = Instant.now();

    public DetectiveConfrontation() {}

    public Long getId() { return id; }
    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }
    public String getAccusedCharCode() { return accusedCharCode; }
    public void setAccusedCharCode(String accusedCharCode) { this.accusedCharCode = accusedCharCode; }
    public String getAccompliceCharCodes() { return accompliceCharCodes; }
    public void setAccompliceCharCodes(String accompliceCharCodes) { this.accompliceCharCodes = accompliceCharCodes; }
    public String getSupportingEvidenceCodes() { return supportingEvidenceCodes; }
    public void setSupportingEvidenceCodes(String supportingEvidenceCodes) { this.supportingEvidenceCodes = supportingEvidenceCodes; }
    public String getReasoningSummary() { return reasoningSummary; }
    public void setReasoningSummary(String reasoningSummary) { this.reasoningSummary = reasoningSummary; }
    public String getSubmittedByName() { return submittedByName; }
    public void setSubmittedByName(String submittedByName) { this.submittedByName = submittedByName; }
    public String getOutcomeTier() { return outcomeTier; }
    public void setOutcomeTier(String outcomeTier) { this.outcomeTier = outcomeTier; }
    public int getTeamScore() { return teamScore; }
    public void setTeamScore(int teamScore) { this.teamScore = teamScore; }
    public String getEndingCode() { return endingCode; }
    public void setEndingCode(String endingCode) { this.endingCode = endingCode; }
    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
}
