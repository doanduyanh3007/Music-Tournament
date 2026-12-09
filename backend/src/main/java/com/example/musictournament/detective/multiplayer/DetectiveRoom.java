package com.example.musictournament.detective.multiplayer;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "detective_rooms", indexes = {
    @Index(name = "idx_det_room_code", columnList = "roomCode", unique = true)
})
public class DetectiveRoom {

    public enum RoomStatus {
        LOBBY,
        INVESTIGATING,
        CONFRONTATION_SUBMITTED,
        CLOSED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 16)
    private String roomCode;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long lockedVersionId;

    @Column(nullable = false, length = 120)
    private String roomName;

    @Column(nullable = false, length = 80)
    private String hostPlayerKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RoomStatus status = RoomStatus.INVESTIGATING;

    @Column(nullable = false)
    private int currentChapterOrder = 1;

    private Integer teamScore;

    @Column(length = 40)
    private String resolvedEndingCode;

    @Column(length = 40)
    private String resolvedEndingTier;

    @Column(length = 180)
    private String resolvedEndingTitle;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String resolvedEpilogue;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public DetectiveRoom() {}

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getLockedVersionId() { return lockedVersionId; }
    public void setLockedVersionId(Long lockedVersionId) { this.lockedVersionId = lockedVersionId; }
    public String getRoomName() { return roomName; }
    public void setRoomName(String roomName) { this.roomName = roomName; }
    public String getHostPlayerKey() { return hostPlayerKey; }
    public void setHostPlayerKey(String hostPlayerKey) { this.hostPlayerKey = hostPlayerKey; }
    public RoomStatus getStatus() { return status; }
    public void setStatus(RoomStatus status) { this.status = status; }
    public int getCurrentChapterOrder() { return currentChapterOrder; }
    public void setCurrentChapterOrder(int currentChapterOrder) { this.currentChapterOrder = currentChapterOrder; }
    public Integer getTeamScore() { return teamScore; }
    public void setTeamScore(Integer teamScore) { this.teamScore = teamScore; }
    public String getResolvedEndingCode() { return resolvedEndingCode; }
    public void setResolvedEndingCode(String resolvedEndingCode) { this.resolvedEndingCode = resolvedEndingCode; }
    public String getResolvedEndingTier() { return resolvedEndingTier; }
    public void setResolvedEndingTier(String resolvedEndingTier) { this.resolvedEndingTier = resolvedEndingTier; }
    public String getResolvedEndingTitle() { return resolvedEndingTitle; }
    public void setResolvedEndingTitle(String resolvedEndingTitle) { this.resolvedEndingTitle = resolvedEndingTitle; }
    public String getResolvedEpilogue() { return resolvedEpilogue; }
    public void setResolvedEpilogue(String resolvedEpilogue) { this.resolvedEpilogue = resolvedEpilogue; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
