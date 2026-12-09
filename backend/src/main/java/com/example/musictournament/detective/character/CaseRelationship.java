package com.example.musictournament.detective.character;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_relationships", indexes = {
    @Index(name = "idx_rel_case_ver", columnList = "caseId, versionId")
})
public class CaseRelationship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String fromCharCode;

    @Column(nullable = false, length = 40)
    private String toCharCode;

    @Column(nullable = false, length = 60)
    private String relationType;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String publicDescription;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseRelationship() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getFromCharCode() { return fromCharCode; }
    public void setFromCharCode(String fromCharCode) { this.fromCharCode = fromCharCode; }
    public String getToCharCode() { return toCharCode; }
    public void setToCharCode(String toCharCode) { this.toCharCode = toCharCode; }
    public String getRelationType() { return relationType; }
    public void setRelationType(String relationType) { this.relationType = relationType; }
    public String getPublicDescription() { return publicDescription; }
    public void setPublicDescription(String publicDescription) { this.publicDescription = publicDescription; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
