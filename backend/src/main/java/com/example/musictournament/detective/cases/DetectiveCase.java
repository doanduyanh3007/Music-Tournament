package com.example.musictournament.detective.cases;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "detective_cases", indexes = {
    @Index(name = "idx_detective_case_code", columnList = "caseCode", unique = true),
    @Index(name = "idx_detective_case_status", columnList = "productionStatus, publicationStatus")
})
public class DetectiveCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String caseCode;

    @Column(nullable = false, length = 200)
    private String title;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String publicDescription;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ContentType contentType = ContentType.ORIGINAL_MYSTERY;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CaseDifficulty difficulty = CaseDifficulty.NORMAL;

    @Column(nullable = false)
    private int chapterCount = 1;

    @Column(nullable = false)
    private int suspectCount = 3;

    @Column(nullable = false)
    private int endingCount = 2;

    @Column(nullable = false, length = 20)
    private String currentVersionNumber = "1.0";

    private Long currentVersionId;

    private Long publishedVersionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProductionStatus productionStatus = ProductionStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ValidationStatus validationStatus = ValidationStatus.NOT_RUN;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PublicationStatus publicationStatus = PublicationStatus.UNPUBLISHED;

    @Column(nullable = false, length = 80)
    private String createdBy = "studio-admin";

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public DetectiveCase() {}

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getCaseCode() { return caseCode; }
    public void setCaseCode(String caseCode) { this.caseCode = caseCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getPublicDescription() { return publicDescription; }
    public void setPublicDescription(String publicDescription) { this.publicDescription = publicDescription; }
    public ContentType getContentType() { return contentType; }
    public void setContentType(ContentType contentType) { this.contentType = contentType; }
    public CaseDifficulty getDifficulty() { return difficulty; }
    public void setDifficulty(CaseDifficulty difficulty) { this.difficulty = difficulty; }
    public int getChapterCount() { return chapterCount; }
    public void setChapterCount(int chapterCount) { this.chapterCount = chapterCount; }
    public int getSuspectCount() { return suspectCount; }
    public void setSuspectCount(int suspectCount) { this.suspectCount = suspectCount; }
    public int getEndingCount() { return endingCount; }
    public void setEndingCount(int endingCount) { this.endingCount = endingCount; }
    public String getCurrentVersionNumber() { return currentVersionNumber; }
    public void setCurrentVersionNumber(String currentVersionNumber) { this.currentVersionNumber = currentVersionNumber; }
    public Long getCurrentVersionId() { return currentVersionId; }
    public void setCurrentVersionId(Long currentVersionId) { this.currentVersionId = currentVersionId; }
    public Long getPublishedVersionId() { return publishedVersionId; }
    public void setPublishedVersionId(Long publishedVersionId) { this.publishedVersionId = publishedVersionId; }
    public ProductionStatus getProductionStatus() { return productionStatus; }
    public void setProductionStatus(ProductionStatus productionStatus) { this.productionStatus = productionStatus; }
    public ValidationStatus getValidationStatus() { return validationStatus; }
    public void setValidationStatus(ValidationStatus validationStatus) { this.validationStatus = validationStatus; }
    public PublicationStatus getPublicationStatus() { return publicationStatus; }
    public void setPublicationStatus(PublicationStatus publicationStatus) { this.publicationStatus = publicationStatus; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
