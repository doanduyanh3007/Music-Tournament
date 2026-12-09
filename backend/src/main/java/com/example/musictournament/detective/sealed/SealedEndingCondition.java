package com.example.musictournament.detective.sealed;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "sealed_ending_conditions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_sealed_ending_case_ver_code", columnNames = {"caseId", "versionId", "endingCode"})
})
public class SealedEndingCondition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 60)
    private String endingCode;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String encryptedRuleAndEpilogue;

    @Column(nullable = false, length = 64)
    private String payloadHash;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public SealedEndingCondition() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getEndingCode() { return endingCode; }
    public void setEndingCode(String endingCode) { this.endingCode = endingCode; }
    public String getEncryptedRuleAndEpilogue() { return encryptedRuleAndEpilogue; }
    public void setEncryptedRuleAndEpilogue(String encryptedRuleAndEpilogue) { this.encryptedRuleAndEpilogue = encryptedRuleAndEpilogue; }
    public String getPayloadHash() { return payloadHash; }
    public void setPayloadHash(String payloadHash) { this.payloadHash = payloadHash; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
