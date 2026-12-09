package com.example.musictournament.detective.evidence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_documents", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_doc_code", columnNames = {"caseId", "versionId", "docCode"})
})
public class CaseDocument {

    public enum DocumentType {
        WITNESS_STATEMENT,
        SUSPECT_STATEMENT,
        AUTOPSY_REPORT,
        FORENSIC_REPORT,
        CAMERA_LOG,
        MESSAGE_LOG,
        FINANCIAL_RECORD,
        SCHEDULE_LOG,
        OTHER
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String docCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private DocumentType docType = DocumentType.OTHER;

    @Column(nullable = false, length = 200)
    private String title;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String contentBody;

    @Column(length = 40)
    private String authorCharCode;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String metadataJson;

    @Column(length = 500)
    private String assetUrl;

    @Column(nullable = false)
    private boolean publicVisible = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseDocument() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getDocCode() { return docCode; }
    public void setDocCode(String docCode) { this.docCode = docCode; }
    public DocumentType getDocType() { return docType; }
    public void setDocType(DocumentType docType) { this.docType = docType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContentBody() { return contentBody; }
    public void setContentBody(String contentBody) { this.contentBody = contentBody; }
    public String getAuthorCharCode() { return authorCharCode; }
    public void setAuthorCharCode(String authorCharCode) { this.authorCharCode = authorCharCode; }
    public String getMetadataJson() { return metadataJson; }
    public void setMetadataJson(String metadataJson) { this.metadataJson = metadataJson; }
    public String getAssetUrl() { return assetUrl; }
    public void setAssetUrl(String assetUrl) { this.assetUrl = assetUrl; }
    public boolean isPublicVisible() { return publicVisible; }
    public void setPublicVisible(boolean publicVisible) { this.publicVisible = publicVisible; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
