package com.example.musictournament.detective.sealed;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SealedCaseSolutionRepository extends JpaRepository<SealedCaseSolution, Long> {
    Optional<SealedCaseSolution> findByCaseIdAndVersionId(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionId(Long caseId, Long versionId);
}
