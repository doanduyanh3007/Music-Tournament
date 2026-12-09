package com.example.musictournament.detective.cases;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "case_versions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_version_num", columnNames = {"caseId", "versionNumber"})
})
public class CaseVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false, length = 20)
    private String versionNumber;

    @Column(nullable = false, length = 60)
    private String versionTag = "Draft";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProductionStatus status = ProductionStatus.DRAFT;

    @Column(length = 500)
    private String changeSummary;

    @Column(length = 500)
    private String changeReason;

    @Column(length = 500)
    private String validationSummary;

    @Column(nullable = false, length = 80)
    private String createdBy = "studio-admin";

    @Column(nullable = false)
    private boolean immutable = false;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseVersion() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public String getVersionNumber() { return versionNumber; }
    public void setVersionNumber(String versionNumber) { this.versionNumber = versionNumber; }
    public String getVersionTag() { return versionTag; }
    public void setVersionTag(String versionTag) { this.versionTag = versionTag; }
    public ProductionStatus getStatus() { return status; }
    public void setStatus(ProductionStatus status) { this.status = status; }
    public String getChangeSummary() { return changeSummary; }
    public void setChangeSummary(String changeSummary) { this.changeSummary = changeSummary; }
    public String getChangeReason() { return changeReason; }
    public void setChangeReason(String changeReason) { this.changeReason = changeReason; }
    public String getValidationSummary() { return validationSummary; }
    public void setValidationSummary(String validationSummary) { this.validationSummary = validationSummary; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public boolean isImmutable() { return immutable; }
    public void setImmutable(boolean immutable) { this.immutable = immutable; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
