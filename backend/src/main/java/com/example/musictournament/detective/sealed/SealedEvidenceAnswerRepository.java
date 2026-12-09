package com.example.musictournament.detective.sealed;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SealedEvidenceAnswerRepository extends JpaRepository<SealedEvidenceAnswer, Long> {
    Optional<SealedEvidenceAnswer> findByCaseIdAndVersionId(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionId(Long caseId, Long versionId);
}
