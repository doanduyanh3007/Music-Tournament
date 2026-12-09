package com.example.musictournament.detective.multiplayer;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DetectiveRoomPlayerRepository extends JpaRepository<DetectiveRoomPlayer, Long> {
    List<DetectiveRoomPlayer> findByRoomIdOrderByJoinedAtAscIdAsc(Long roomId);
    Optional<DetectiveRoomPlayer> findByRoomIdAndPlayerKey(Long roomId, String playerKey);
    long countByRoomId(Long roomId);
}
