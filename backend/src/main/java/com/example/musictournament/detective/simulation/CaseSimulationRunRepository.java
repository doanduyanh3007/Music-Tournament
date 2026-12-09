package com.example.musictournament.detective.simulation;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CaseSimulationRunRepository extends JpaRepository<CaseSimulationRun, Long> {
    List<CaseSimulationRun> findByCaseIdAndVersionIdOrderByExecutedAtDescIdDesc(Long caseId, Long versionId);
    void deleteByCaseIdAndVersionId(Long caseId, Long versionId);
}
