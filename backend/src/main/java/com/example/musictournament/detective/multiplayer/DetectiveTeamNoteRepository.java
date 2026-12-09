package com.example.musictournament.detective.multiplayer;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DetectiveTeamNoteRepository extends JpaRepository<DetectiveTeamNote, Long> {
    List<DetectiveTeamNote> findByRoomIdOrderByCreatedAtDescIdDesc(Long roomId);
}
