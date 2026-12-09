package com.example.musictournament.detective.validation;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "case_validation_runs", indexes = {
    @Index(name = "idx_val_run_case_ver", columnList = "caseId, versionId")
})
public class CaseValidationRun {

    public enum ValidationRunStatus {
        PASSED,
        FAILED,
        BLOCKED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 30)
    private String runType = "FULL";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ValidationRunStatus status = ValidationRunStatus.FAILED;

    @Column(nullable = false)
    private boolean structuralPassed = false;

    @Column(nullable = false)
    private boolean securityPassed = false;

    @Column(nullable = false)
    private boolean logicalPassed = false;

    @Column(nullable = false)
    private int criticalCount = 0;

    @Column(nullable = false)
    private int highCount = 0;

    @Column(nullable = false)
    private int mediumCount = 0;

    @Column(nullable = false)
    private int lowCount = 0;

    @Column(nullable = false)
    private Instant startedAt = Instant.now();

    private Instant finishedAt;

    public CaseValidationRun() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getRunType() { return runType; }
    public void setRunType(String runType) { this.runType = runType; }
    public ValidationRunStatus getStatus() { return status; }
    public void setStatus(ValidationRunStatus status) { this.status = status; }
    public boolean isStructuralPassed() { return structuralPassed; }
    public void setStructuralPassed(boolean structuralPassed) { this.structuralPassed = structuralPassed; }
    public boolean isSecurityPassed() { return securityPassed; }
    public void setSecurityPassed(boolean securityPassed) { this.securityPassed = securityPassed; }
    public boolean isLogicalPassed() { return logicalPassed; }
    public void setLogicalPassed(boolean logicalPassed) { this.logicalPassed = logicalPassed; }
    public int getCriticalCount() { return criticalCount; }
    public void setCriticalCount(int criticalCount) { this.criticalCount = criticalCount; }
    public int getHighCount() { return highCount; }
    public void setHighCount(int highCount) { this.highCount = highCount; }
    public int getMediumCount() { return mediumCount; }
    public void setMediumCount(int mediumCount) { this.mediumCount = mediumCount; }
    public int getLowCount() { return lowCount; }
    public void setLowCount(int lowCount) { this.lowCount = lowCount; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
}
