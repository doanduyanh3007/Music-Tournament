package com.example.musictournament.detective.validation;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CaseValidationIssueRepository extends JpaRepository<CaseValidationIssue, Long> {
    List<CaseValidationIssue> findByValidationRunIdOrderBySeverityAscIdAsc(Long validationRunId);
}
