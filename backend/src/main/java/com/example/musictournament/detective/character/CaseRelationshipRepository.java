package com.example.musictournament.detective.character;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseRelationshipRepository extends JpaRepository<CaseRelationship, Long> {
    List<CaseRelationship> findByCaseIdAndVersionIdOrderByIdAsc(Long caseId, Long versionId);
}
