package com.example.musictournament.detective.multiplayer;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DetectiveHighlightRepository extends JpaRepository<DetectiveHighlight, Long> {
    List<DetectiveHighlight> findByRoomIdOrderByCreatedAtDescIdDesc(Long roomId);
}
