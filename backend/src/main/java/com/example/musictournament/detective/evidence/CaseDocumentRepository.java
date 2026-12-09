package com.example.musictournament.detective.evidence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseDocumentRepository extends JpaRepository<CaseDocument, Long> {
    List<CaseDocument> findByCaseIdAndVersionIdOrderByDocCodeAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(Long caseId, Long versionId, String docCode);
}
