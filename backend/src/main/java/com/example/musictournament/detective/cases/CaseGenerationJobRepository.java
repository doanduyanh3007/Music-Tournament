package com.example.musictournament.detective.cases;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface CaseGenerationJobRepository extends JpaRepository<CaseGenerationJob, Long> {
    List<CaseGenerationJob> findByCaseIdOrderByCreatedAtDesc(Long caseId);
    long countByStatusIn(Collection<JobStatus> statuses);
}
