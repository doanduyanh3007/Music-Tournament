package com.example.musictournament.detective.multiplayer;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "detective_team_decisions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_team_decision_q", columnNames = {"roomId", "questionCode"})
})
public class DetectiveTeamDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long roomId;

    @Column(nullable = false, length = 40)
    private String chapterCode;

    @Column(nullable = false, length = 40)
    private String questionCode;

    @Column(nullable = false, length = 300)
    private String selectedAnswer;

    @Column(nullable = false, length = 80)
    private String proposedByPlayerKey;

    @Column(nullable = false, length = 80)
    private String proposedByName;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String approvedPlayerKeysJson = "[]";

    @Column(nullable = false)
    private boolean consensusReached = false;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public DetectiveTeamDecision() {}

    public Long getId() { return id; }
    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }
    public String getChapterCode() { return chapterCode; }
    public void setChapterCode(String chapterCode) { this.chapterCode = chapterCode; }
    public String getQuestionCode() { return questionCode; }
    public void setQuestionCode(String questionCode) { this.questionCode = questionCode; }
    public String getSelectedAnswer() { return selectedAnswer; }
    public void setSelectedAnswer(String selectedAnswer) { this.selectedAnswer = selectedAnswer; }
    public String getProposedByPlayerKey() { return proposedByPlayerKey; }
    public void setProposedByPlayerKey(String proposedByPlayerKey) { this.proposedByPlayerKey = proposedByPlayerKey; }
    public String getProposedByName() { return proposedByName; }
    public void setProposedByName(String proposedByName) { this.proposedByName = proposedByName; }
    public String getApprovedPlayerKeysJson() { return approvedPlayerKeysJson; }
    public void setApprovedPlayerKeysJson(String approvedPlayerKeysJson) { this.approvedPlayerKeysJson = approvedPlayerKeysJson; }
    public boolean isConsensusReached() { return consensusReached; }
    public void setConsensusReached(boolean consensusReached) { this.consensusReached = consensusReached; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
