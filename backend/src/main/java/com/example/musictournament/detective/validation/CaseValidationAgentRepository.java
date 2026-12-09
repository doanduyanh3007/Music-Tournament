package com.example.musictournament.detective.validation;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CaseValidationAgentRepository extends JpaRepository<CaseValidationAgent, Long> {
    List<CaseValidationAgent> findByValidationRunIdOrderByIdAsc(Long validationRunId);
}
