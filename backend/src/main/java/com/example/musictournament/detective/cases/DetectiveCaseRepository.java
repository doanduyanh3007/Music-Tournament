package com.example.musictournament.detective.cases;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DetectiveCaseRepository extends JpaRepository<DetectiveCase, Long> {
    Optional<DetectiveCase> findByCaseCodeIgnoreCase(String caseCode);
    boolean existsByCaseCodeIgnoreCase(String caseCode);
    List<DetectiveCase> findAllByOrderByUpdatedAtDesc();
    List<DetectiveCase> findByPublicationStatusOrderByUpdatedAtDesc(PublicationStatus publicationStatus);
}
