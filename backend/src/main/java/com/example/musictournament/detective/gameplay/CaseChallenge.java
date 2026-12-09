package com.example.musictournament.detective.gameplay;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_challenges", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_challenge_code", columnNames = {"caseId", "versionId", "challengeCode"})
})
public class CaseChallenge {

    public enum ChallengeType {
        CONTRADICTION_HUNT,
        TIMELINE_RECONSTRUCT,
        HYPOTHESIS_TEST,
        CONFRONTATION
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String chapterCode;

    @Column(nullable = false, length = 40)
    private String challengeCode;

    @Column(nullable = false, length = 180)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ChallengeType challengeType = ChallengeType.CONTRADICTION_HUNT;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String configJson;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseChallenge() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getChapterCode() { return chapterCode; }
    public void setChapterCode(String chapterCode) { this.chapterCode = chapterCode; }
    public String getChallengeCode() { return challengeCode; }
    public void setChallengeCode(String challengeCode) { this.challengeCode = challengeCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public ChallengeType getChallengeType() { return challengeType; }
    public void setChallengeType(ChallengeType challengeType) { this.challengeType = challengeType; }
    public String getConfigJson() { return configJson; }
    public void setConfigJson(String configJson) { this.configJson = configJson; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
