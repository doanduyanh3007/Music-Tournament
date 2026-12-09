package com.example.musictournament.detective.multiplayer;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DetectiveTeamDecisionRepository extends JpaRepository<DetectiveTeamDecision, Long> {
    List<DetectiveTeamDecision> findByRoomIdOrderByQuestionCodeAsc(Long roomId);
    Optional<DetectiveTeamDecision> findByRoomIdAndQuestionCodeIgnoreCase(Long roomId, String questionCode);
}
