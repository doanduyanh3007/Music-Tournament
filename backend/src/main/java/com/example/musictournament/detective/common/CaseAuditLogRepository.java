package com.example.musictournament.detective.common;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseAuditLogRepository extends JpaRepository<CaseAuditLog, Long> {
    List<CaseAuditLog> findByCaseIdOrderByCreatedAtDesc(Long caseId);
    List<CaseAuditLog> findTop50ByOrderByCreatedAtDesc();
}
