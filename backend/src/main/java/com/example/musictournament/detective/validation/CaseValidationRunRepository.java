package com.example.musictournament.detective.validation;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CaseValidationRunRepository extends JpaRepository<CaseValidationRun, Long> {
    Optional<CaseValidationRun> findTopByCaseIdAndVersionIdOrderByStartedAtDescIdDesc(Long caseId, Long versionId);
    List<CaseValidationRun> findByCaseIdAndVersionIdOrderByStartedAtDescIdDesc(Long caseId, Long versionId);
}
