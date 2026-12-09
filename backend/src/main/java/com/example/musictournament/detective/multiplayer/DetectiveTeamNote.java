package com.example.musictournament.detective.multiplayer;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "detective_team_notes", indexes = {
    @Index(name = "idx_team_note_room", columnList = "roomId")
})
public class DetectiveTeamNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long roomId;

    @Column(nullable = false, length = 150)
    private String title;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String content;

    @Column(length = 40)
    private String linkedDocCode;

    @Column(length = 40)
    private String linkedHypothesisCode;

    @Column(nullable = false, length = 80)
    private String authorPlayerKey;

    @Column(nullable = false, length = 80)
    private String authorName;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public DetectiveTeamNote() {}

    public Long getId() { return id; }
    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getLinkedDocCode() { return linkedDocCode; }
    public void setLinkedDocCode(String linkedDocCode) { this.linkedDocCode = linkedDocCode; }
    public String getLinkedHypothesisCode() { return linkedHypothesisCode; }
    public void setLinkedHypothesisCode(String linkedHypothesisCode) { this.linkedHypothesisCode = linkedHypothesisCode; }
    public String getAuthorPlayerKey() { return authorPlayerKey; }
    public void setAuthorPlayerKey(String authorPlayerKey) { this.authorPlayerKey = authorPlayerKey; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
