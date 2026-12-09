package com.example.musictournament.detective.gameplay;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseEndingRepository extends JpaRepository<CaseEnding, Long> {
    List<CaseEnding> findByCaseIdAndVersionIdOrderByEndingCodeAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndEndingCodeIgnoreCase(Long caseId, Long versionId, String endingCode);
}
