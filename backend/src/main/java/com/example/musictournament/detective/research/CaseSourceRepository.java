package com.example.musictournament.detective.research;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseSourceRepository extends JpaRepository<CaseSource, Long> {
    List<CaseSource> findByCaseIdAndVersionIdOrderByCreatedAtAsc(Long caseId, Long versionId);
}
