package com.example.musictournament.detective.character;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "case_characters", uniqueConstraints = {
    @UniqueConstraint(name = "uk_case_char_code", columnNames = {"caseId", "versionId", "charCode"})
})
public class CaseCharacter {

    public enum CharacterRoleType {
        SUSPECT,
        WITNESS,
        VICTIM,
        INFORMANT,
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
    private String charCode;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CharacterRoleType roleType = CharacterRoleType.SUSPECT;

    @Column(length = 120)
    private String occupation;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String publicBio;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String alibiSummary;

    @Column(length = 500)
    private String avatarUrl;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public CaseCharacter() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getCharCode() { return charCode; }
    public void setCharCode(String charCode) { this.charCode = charCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public CharacterRoleType getRoleType() { return roleType; }
    public void setRoleType(CharacterRoleType roleType) { this.roleType = roleType; }
    public String getOccupation() { return occupation; }
    public void setOccupation(String occupation) { this.occupation = occupation; }
    public String getPublicBio() { return publicBio; }
    public void setPublicBio(String publicBio) { this.publicBio = publicBio; }
    public String getAlibiSummary() { return alibiSummary; }
    public void setAlibiSummary(String alibiSummary) { this.alibiSummary = alibiSummary; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
