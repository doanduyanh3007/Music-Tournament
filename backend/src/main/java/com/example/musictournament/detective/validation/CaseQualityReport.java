package com.example.musictournament.detective.validation;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_quality_reports", indexes = {
    @Index(name = "idx_quality_case_ver", columnList = "caseId, versionId")
})
public class CaseQualityReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false)
    private Long validationRunId;

    @Column(nullable = false)
    private boolean readyForReview = false;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String summaryJson;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseQualityReport() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public Long getValidationRunId() { return validationRunId; }
    public void setValidationRunId(Long validationRunId) { this.validationRunId = validationRunId; }
    public boolean isReadyForReview() { return readyForReview; }
    public void setReadyForReview(boolean readyForReview) { this.readyForReview = readyForReview; }
    public String getSummaryJson() { return summaryJson; }
    public void setSummaryJson(String summaryJson) { this.summaryJson = summaryJson; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
