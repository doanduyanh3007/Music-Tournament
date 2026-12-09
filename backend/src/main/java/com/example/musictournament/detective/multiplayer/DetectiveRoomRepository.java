package com.example.musictournament.detective.multiplayer;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface DetectiveRoomRepository extends JpaRepository<DetectiveRoom, Long> {
    Optional<DetectiveRoom> findByRoomCodeIgnoreCase(String roomCode);
    boolean existsByRoomCodeIgnoreCase(String roomCode);
}
