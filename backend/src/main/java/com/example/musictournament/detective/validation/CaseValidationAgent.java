package com.example.musictournament.detective.validation;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_validation_agents", indexes = {
    @Index(name = "idx_val_agent_run", columnList = "validationRunId")
})
public class CaseValidationAgent {

    public enum AuditorRole {
        TIMELINE_AUDITOR,
        EVIDENCE_ANALYST,
        SUSPECT_SIMULATOR,
        DEFENSE_ATTORNEY,
        CHIEF_INVESTIGATOR
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long validationRunId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AuditorRole agentName;

    @Column(nullable = false, length = 20)
    private String verdict = "PASS";

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String reportJson;

    @Column(nullable = false)
    private Instant executedAt = Instant.now();

    public CaseValidationAgent() {}

    public Long getId() { return id; }
    public Long getValidationRunId() { return validationRunId; }
    public void setValidationRunId(Long validationRunId) { this.validationRunId = validationRunId; }
    public AuditorRole getAgentName() { return agentName; }
    public void setAgentName(AuditorRole agentName) { this.agentName = agentName; }
    public String getVerdict() { return verdict; }
    public void setVerdict(String verdict) { this.verdict = verdict; }
    public String getReportJson() { return reportJson; }
    public void setReportJson(String reportJson) { this.reportJson = reportJson; }
    public Instant getExecutedAt() { return executedAt; }
    public void setExecutedAt(Instant executedAt) { this.executedAt = executedAt; }
}
