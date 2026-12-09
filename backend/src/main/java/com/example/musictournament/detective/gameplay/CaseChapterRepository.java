package com.example.musictournament.detective.gameplay;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseChapterRepository extends JpaRepository<CaseChapter, Long> {
    List<CaseChapter> findByCaseIdAndVersionIdOrderByChapterOrderAscIdAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndChapterCodeIgnoreCase(Long caseId, Long versionId, String chapterCode);
}
