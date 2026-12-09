package com.example.musictournament.detective.sealed;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface SealedEndingConditionRepository extends JpaRepository<SealedEndingCondition, Long> {
    List<SealedEndingCondition> findByCaseIdAndVersionId(Long caseId, Long versionId);
    Optional<SealedEndingCondition> findByCaseIdAndVersionIdAndEndingCode(Long caseId, Long versionId, String endingCode);
    long countByCaseIdAndVersionId(Long caseId, Long versionId);
}
