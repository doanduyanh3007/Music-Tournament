package com.example.musictournament.detective.multiplayer;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DetectiveConfrontationRepository extends JpaRepository<DetectiveConfrontation, Long> {
    List<DetectiveConfrontation> findByRoomIdOrderBySubmittedAtDesc(Long roomId);
}
