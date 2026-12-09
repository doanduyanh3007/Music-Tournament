package com.example.musictournament.detective.gameplay;

import jakarta.persistence.*;

@Entity
@Table(name = "case_chapter_documents", uniqueConstraints = {
    @UniqueConstraint(name = "uk_chapter_doc", columnNames = {"caseId", "versionId", "chapterCode", "docCode"})
})
public class CaseChapterDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String chapterCode;

    @Column(nullable = false, length = 40)
    private String docCode;

    @Column(nullable = false)
    private int unlockOrder = 1;

    public CaseChapterDocument() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getChapterCode() { return chapterCode; }
    public void setChapterCode(String chapterCode) { this.chapterCode = chapterCode; }
    public String getDocCode() { return docCode; }
    public void setDocCode(String docCode) { this.docCode = docCode; }
    public int getUnlockOrder() { return unlockOrder; }
    public void setUnlockOrder(int unlockOrder) { this.unlockOrder = unlockOrder; }
}
