package com.example.musictournament.detective.evidence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseEvidenceRepository extends JpaRepository<CaseEvidence, Long> {
    List<CaseEvidence> findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndEvidenceCodeIgnoreCase(Long caseId, Long versionId, String evidenceCode);
    boolean existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(Long caseId, Long versionId, String docCode);
}
