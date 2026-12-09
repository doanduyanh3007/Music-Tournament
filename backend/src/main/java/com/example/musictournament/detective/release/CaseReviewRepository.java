package com.example.musictournament.detective.release;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseReviewRepository extends JpaRepository<CaseReview, Long> {
    List<CaseReview> findByCaseIdOrderByCreatedAtDesc(Long caseId);
}
