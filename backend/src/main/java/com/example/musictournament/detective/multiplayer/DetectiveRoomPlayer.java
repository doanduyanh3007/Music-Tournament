package com.example.musictournament.detective.multiplayer;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "detective_room_players", uniqueConstraints = {
    @UniqueConstraint(name = "uk_det_room_player", columnNames = {"roomId", "playerKey"})
})
public class DetectiveRoomPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long roomId;

    @Column(nullable = false, length = 80)
    private String playerKey;

    @Column(nullable = false, length = 80)
    private String displayName;

    @Column(nullable = false)
    private boolean host = false;

    @Column(nullable = false)
    private Instant joinedAt = Instant.now();

    public DetectiveRoomPlayer() {}

    public Long getId() { return id; }
    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }
    public String getPlayerKey() { return playerKey; }
    public void setPlayerKey(String playerKey) { this.playerKey = playerKey; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public boolean isHost() { return host; }
    public void setHost(boolean host) { this.host = host; }
    public Instant getJoinedAt() { return joinedAt; }
    public void setJoinedAt(Instant joinedAt) { this.joinedAt = joinedAt; }
}
