package com.example.musictournament.detective.validation;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CaseQualityReportRepository extends JpaRepository<CaseQualityReport, Long> {
    Optional<CaseQualityReport> findTopByCaseIdAndVersionIdOrderByCreatedAtDescIdDesc(Long caseId, Long versionId);
}
