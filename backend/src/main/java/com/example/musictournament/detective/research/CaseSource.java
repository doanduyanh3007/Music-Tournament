package com.example.musictournament.detective.research;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_sources", indexes = {
    @Index(name = "idx_source_case_ver", columnList = "caseId, versionId")
})
public class CaseSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 255)
    private String sourceTitle;

    @Column(nullable = false, length = 500)
    private String sourceUrl;

    @Column(nullable = false, length = 150)
    private String authorOrAgency;

    @Column(length = 40)
    private String publishedDate;

    @Column(length = 120)
    private String licenseNote;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String usedInformationSummary;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseSource() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getSourceTitle() { return sourceTitle; }
    public void setSourceTitle(String sourceTitle) { this.sourceTitle = sourceTitle; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getAuthorOrAgency() { return authorOrAgency; }
    public void setAuthorOrAgency(String authorOrAgency) { this.authorOrAgency = authorOrAgency; }
    public String getPublishedDate() { return publishedDate; }
    public void setPublishedDate(String publishedDate) { this.publishedDate = publishedDate; }
    public String getLicenseNote() { return licenseNote; }
    public void setLicenseNote(String licenseNote) { this.licenseNote = licenseNote; }
    public String getUsedInformationSummary() { return usedInformationSummary; }
    public void setUsedInformationSummary(String usedInformationSummary) { this.usedInformationSummary = usedInformationSummary; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
