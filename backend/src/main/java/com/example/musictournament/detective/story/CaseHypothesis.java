package com.example.musictournament.detective.story;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_hypotheses", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_hypothesis_code", columnNames = {"caseId", "versionId", "hypothesisCode"})
})
public class CaseHypothesis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String hypothesisCode;

    @Column(nullable = false, length = 180)
    private String title;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String description;

    @Column(length = 40)
    private String suspectCharCode;

    @Column(nullable = false)
    private boolean competingHypothesis = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseHypothesis() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getHypothesisCode() { return hypothesisCode; }
    public void setHypothesisCode(String hypothesisCode) { this.hypothesisCode = hypothesisCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSuspectCharCode() { return suspectCharCode; }
    public void setSuspectCharCode(String suspectCharCode) { this.suspectCharCode = suspectCharCode; }
    public boolean isCompetingHypothesis() { return competingHypothesis; }
    public void setCompetingHypothesis(boolean competingHypothesis) { this.competingHypothesis = competingHypothesis; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
