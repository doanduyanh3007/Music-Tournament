package com.example.musictournament.detective.simulation;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_simulation_runs", indexes = {
    @Index(name = "idx_sim_case_ver", columnList = "caseId, versionId")
})
public class CaseSimulationRun {

    public enum PlaytestPersona {
        DOCUMENT_READER,
        TESTIMONY_FOCUSED,
        TIMELINE_FOCUSED,
        SKEPTICAL_GROUP,
        COLLABORATIVE_DEBATE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private PlaytestPersona personaStyle;

    @Column(nullable = false)
    private double completionRate;

    @Column(nullable = false)
    private double guessRiskScore;

    @Column(length = 40)
    private String endingReachedCode;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String missedEvidenceJson;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String findingsJson;

    @Column(nullable = false)
    private boolean humanPlaytestRequired = true;

    @Column(nullable = false)
    private Instant executedAt = Instant.now();

    public CaseSimulationRun() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public PlaytestPersona getPersonaStyle() { return personaStyle; }
    public void setPersonaStyle(PlaytestPersona personaStyle) { this.personaStyle = personaStyle; }
    public double getCompletionRate() { return completionRate; }
    public void setCompletionRate(double completionRate) { this.completionRate = completionRate; }
    public double getGuessRiskScore() { return guessRiskScore; }
    public void setGuessRiskScore(double guessRiskScore) { this.guessRiskScore = guessRiskScore; }
    public String getEndingReachedCode() { return endingReachedCode; }
    public void setEndingReachedCode(String endingReachedCode) { this.endingReachedCode = endingReachedCode; }
    public String getMissedEvidenceJson() { return missedEvidenceJson; }
    public void setMissedEvidenceJson(String missedEvidenceJson) { this.missedEvidenceJson = missedEvidenceJson; }
    public String getFindingsJson() { return findingsJson; }
    public void setFindingsJson(String findingsJson) { this.findingsJson = findingsJson; }
    public boolean isHumanPlaytestRequired() { return humanPlaytestRequired; }
    public void setHumanPlaytestRequired(boolean humanPlaytestRequired) { this.humanPlaytestRequired = humanPlaytestRequired; }
    public Instant getExecutedAt() { return executedAt; }
    public void setExecutedAt(Instant executedAt) { this.executedAt = executedAt; }
}
