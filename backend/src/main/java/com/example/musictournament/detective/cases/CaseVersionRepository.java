package com.example.musictournament.detective.cases;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CaseVersionRepository extends JpaRepository<CaseVersion, Long> {
    List<CaseVersion> findByCaseIdOrderByCreatedAtDesc(Long caseId);
    Optional<CaseVersion> findByCaseIdAndVersionNumber(Long caseId, String versionNumber);
}
