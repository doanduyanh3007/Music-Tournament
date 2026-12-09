package com.example.musictournament.detective.timeline;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseTimelineEventRepository extends JpaRepository<CaseTimelineEvent, Long> {
    List<CaseTimelineEvent> findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndEventCodeIgnoreCase(Long caseId, Long versionId, String eventCode);
}
