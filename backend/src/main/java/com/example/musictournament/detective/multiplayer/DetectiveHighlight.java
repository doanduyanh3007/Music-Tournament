package com.example.musictournament.detective.multiplayer;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "detective_highlights", indexes = {
    @Index(name = "idx_highlight_room", columnList = "roomId")
})
public class DetectiveHighlight {

    public enum HighlightVisibility {
        PRIVATE,
        SHARED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long roomId;

    @Column(nullable = false, length = 40)
    private String docCode;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String quoteText;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String noteText;

    @Column(length = 20)
    private String color = "crimson";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HighlightVisibility visibility = HighlightVisibility.SHARED;

    @Column(nullable = false, length = 80)
    private String authorPlayerKey;

    @Column(nullable = false, length = 80)
    private String authorName;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public DetectiveHighlight() {}

    public Long getId() { return id; }
    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }
    public String getDocCode() { return docCode; }
    public void setDocCode(String docCode) { this.docCode = docCode; }
    public String getQuoteText() { return quoteText; }
    public void setQuoteText(String quoteText) { this.quoteText = quoteText; }
    public String getNoteText() { return noteText; }
    public void setNoteText(String noteText) { this.noteText = noteText; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public HighlightVisibility getVisibility() { return visibility; }
    public void setVisibility(HighlightVisibility visibility) { this.visibility = visibility; }
    public String getAuthorPlayerKey() { return authorPlayerKey; }
    public void setAuthorPlayerKey(String authorPlayerKey) { this.authorPlayerKey = authorPlayerKey; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
