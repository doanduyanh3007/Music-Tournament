package com.example.musictournament.detective.story;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseHypothesisRepository extends JpaRepository<CaseHypothesis, Long> {
    List<CaseHypothesis> findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndHypothesisCodeIgnoreCase(Long caseId, Long versionId, String hypothesisCode);
}
