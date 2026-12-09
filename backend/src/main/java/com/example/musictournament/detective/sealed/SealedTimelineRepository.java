package com.example.musictournament.detective.sealed;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SealedTimelineRepository extends JpaRepository<SealedTimeline, Long> {
    Optional<SealedTimeline> findByCaseIdAndVersionId(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionId(Long caseId, Long versionId);
}
