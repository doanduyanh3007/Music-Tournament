package com.example.musictournament.detective.evidence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EvidenceRelationRepository extends JpaRepository<EvidenceRelation, Long> {
    List<EvidenceRelation> findByCaseIdAndVersionIdOrderByIdAsc(Long caseId, Long versionId);
}
