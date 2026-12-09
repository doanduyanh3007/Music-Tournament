package com.example.musictournament.detective.evidence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "evidence_relations", indexes = {
    @Index(name = "idx_ev_rel_case_ver", columnList = "caseId, versionId")
})
public class EvidenceRelation {

    public enum GraphNodeType {
        EVIDENCE,
        CHARACTER,
        EVENT,
        HYPOTHESIS,
        DOCUMENT,
        ENDING
    }

    public enum GraphRelationType {
        SUPPORTS,
        CONTRADICTS,
        REFUTES,
        DEPENDS_ON,
        CONNECTS_TO
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private GraphNodeType sourceNodeType;

    @Column(nullable = false, length = 40)
    private String sourceNodeCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private GraphNodeType targetNodeType;

    @Column(nullable = false, length = 40)
    private String targetNodeCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private GraphRelationType relationType;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String rationale;

    @Column(nullable = false, length = 40)
    private String proofDocCode;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public EvidenceRelation() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public GraphNodeType getSourceNodeType() { return sourceNodeType; }
    public void setSourceNodeType(GraphNodeType sourceNodeType) { this.sourceNodeType = sourceNodeType; }
    public String getSourceNodeCode() { return sourceNodeCode; }
    public void setSourceNodeCode(String sourceNodeCode) { this.sourceNodeCode = sourceNodeCode; }
    public GraphNodeType getTargetNodeType() { return targetNodeType; }
    public void setTargetNodeType(GraphNodeType targetNodeType) { this.targetNodeType = targetNodeType; }
    public String getTargetNodeCode() { return targetNodeCode; }
    public void setTargetNodeCode(String targetNodeCode) { this.targetNodeCode = targetNodeCode; }
    public GraphRelationType getRelationType() { return relationType; }
    public void setRelationType(GraphRelationType relationType) { this.relationType = relationType; }
    public String getRationale() { return rationale; }
    public void setRationale(String rationale) { this.rationale = rationale; }
    public String getProofDocCode() { return proofDocCode; }
    public void setProofDocCode(String proofDocCode) { this.proofDocCode = proofDocCode; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
