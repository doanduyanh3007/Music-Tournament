package com.example.musictournament.detective.gameplay;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_questions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_question_code", columnNames = {"caseId", "versionId", "questionCode"})
})
public class CaseQuestion {

    public enum QuestionType {
        MULTI_CHOICE,
        SHORT_TEXT,
        SUSPECT_ACCUSATION,
        TIMELINE_ORDER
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
    private String questionCode;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String prompt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private QuestionType questionType = QuestionType.MULTI_CHOICE;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String optionsJson;

    @Column(nullable = false)
    private int maxPoints = 10;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseQuestion() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getChapterCode() { return chapterCode; }
    public void setChapterCode(String chapterCode) { this.chapterCode = chapterCode; }
    public String getQuestionCode() { return questionCode; }
    public void setQuestionCode(String questionCode) { this.questionCode = questionCode; }
    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }
    public QuestionType getQuestionType() { return questionType; }
    public void setQuestionType(QuestionType questionType) { this.questionType = questionType; }
    public String getOptionsJson() { return optionsJson; }
    public void setOptionsJson(String optionsJson) { this.optionsJson = optionsJson; }
    public int getMaxPoints() { return maxPoints; }
    public void setMaxPoints(int maxPoints) { this.maxPoints = maxPoints; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
