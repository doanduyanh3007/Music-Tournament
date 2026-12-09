package com.example.musictournament.detective.evidence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_evidence", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_evidence_code", columnNames = {"caseId", "versionId", "evidenceCode"})
})
public class CaseEvidence {

    public enum EvidencePurpose {
        PROVIDE_INFO,
        CONFIRM_TESTIMONY,
        CREATE_CONTRADICTION,
        ELIMINATE_SUSPECT,
        SUPPORT_HYPOTHESIS,
        REFUTE_HYPOTHESIS,
        OPEN_NEW_LEAD
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String evidenceCode;

    @Column(nullable = false, length = 40)
    private String docCode;

    @Column(nullable = false, length = 180)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EvidencePurpose purpose = EvidencePurpose.PROVIDE_INFO;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String summary;

    @Column(nullable = false)
    private boolean redHerring = false;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseEvidence() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getEvidenceCode() { return evidenceCode; }
    public void setEvidenceCode(String evidenceCode) { this.evidenceCode = evidenceCode; }
    public String getDocCode() { return docCode; }
    public void setDocCode(String docCode) { this.docCode = docCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public EvidencePurpose getPurpose() { return purpose; }
    public void setPurpose(EvidencePurpose purpose) { this.purpose = purpose; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public boolean isRedHerring() { return redHerring; }
    public void setRedHerring(boolean redHerring) { this.redHerring = redHerring; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
