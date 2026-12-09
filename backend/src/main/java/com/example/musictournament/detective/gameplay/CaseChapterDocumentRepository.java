package com.example.musictournament.detective.gameplay;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseChapterDocumentRepository extends JpaRepository<CaseChapterDocument, Long> {
    List<CaseChapterDocument> findByCaseIdAndVersionIdOrderByUnlockOrderAscIdAsc(Long caseId, Long versionId);
    List<CaseChapterDocument> findByCaseIdAndVersionIdAndChapterCodeIgnoreCaseOrderByUnlockOrderAscIdAsc(Long caseId, Long versionId, String chapterCode);
    boolean existsByCaseIdAndVersionIdAndChapterCodeIgnoreCaseAndDocCodeIgnoreCase(Long caseId, Long versionId, String chapterCode, String docCode);
}
