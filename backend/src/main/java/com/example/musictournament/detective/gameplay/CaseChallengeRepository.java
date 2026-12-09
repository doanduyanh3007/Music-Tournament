package com.example.musictournament.detective.gameplay;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseChallengeRepository extends JpaRepository<CaseChallenge, Long> {
    List<CaseChallenge> findByCaseIdAndVersionIdOrderByChallengeCodeAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndChallengeCodeIgnoreCase(Long caseId, Long versionId, String challengeCode);
}
