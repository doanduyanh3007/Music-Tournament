package com.example.musictournament.detective.gameplay;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseEndingConditionRepository extends JpaRepository<CaseEndingCondition, Long> {
    List<CaseEndingCondition> findByCaseIdAndVersionIdOrderByIdAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndConditionCodeIgnoreCase(Long caseId, Long versionId, String conditionCode);
}
