package com.example.musictournament.detective.gameplay;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_chapters", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_chapter_code", columnNames = {"caseId", "versionId", "chapterCode"})
})
public class CaseChapter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String chapterCode;

    @Column(nullable = false)
    private int chapterOrder = 1;

    @Column(nullable = false, length = 180)
    private String title;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String briefing;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String unlockConditionJson;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseChapter() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getChapterCode() { return chapterCode; }
    public void setChapterCode(String chapterCode) { this.chapterCode = chapterCode; }
    public int getChapterOrder() { return chapterOrder; }
    public void setChapterOrder(int chapterOrder) { this.chapterOrder = chapterOrder; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBriefing() { return briefing; }
    public void setBriefing(String briefing) { this.briefing = briefing; }
    public String getUnlockConditionJson() { return unlockConditionJson; }
    public void setUnlockConditionJson(String unlockConditionJson) { this.unlockConditionJson = unlockConditionJson; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
