package com.example.musictournament.detective.sealed;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "sealed_evidence_answers", uniqueConstraints = {
    @UniqueConstraint(name = "uk_sealed_answers_case_ver", columnNames = {"caseId", "versionId"})
})
public class SealedEvidenceAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String encryptedAnswerMap;

    @Column(nullable = false, length = 64)
    private String payloadHash;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public SealedEvidenceAnswer() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getEncryptedAnswerMap() { return encryptedAnswerMap; }
    public void setEncryptedAnswerMap(String encryptedAnswerMap) { this.encryptedAnswerMap = encryptedAnswerMap; }
    public String getPayloadHash() { return payloadHash; }
    public void setPayloadHash(String payloadHash) { this.payloadHash = payloadHash; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
