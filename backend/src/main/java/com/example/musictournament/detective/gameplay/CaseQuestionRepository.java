package com.example.musictournament.detective.gameplay;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseQuestionRepository extends JpaRepository<CaseQuestion, Long> {
    List<CaseQuestion> findByCaseIdAndVersionIdOrderByQuestionCodeAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndQuestionCodeIgnoreCase(Long caseId, Long versionId, String questionCode);
}
