package com.example.musictournament.detective.gameplay;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_endings", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_ending_code", columnNames = {"caseId", "versionId", "endingCode"})
})
public class CaseEnding {

    public enum EndingTier {
        TRUE_SOLVE,
        PARTIAL_SOLVE,
        WRONG_ACCUSED,
        COLD_CASE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String endingCode;

    @Column(nullable = false, length = 180)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EndingTier endingTier = EndingTier.TRUE_SOLVE;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String publicSummary;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseEnding() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getEndingCode() { return endingCode; }
    public void setEndingCode(String endingCode) { this.endingCode = endingCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public EndingTier getEndingTier() { return endingTier; }
    public void setEndingTier(EndingTier endingTier) { this.endingTier = endingTier; }
    public String getPublicSummary() { return publicSummary; }
    public void setPublicSummary(String publicSummary) { this.publicSummary = publicSummary; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
