package com.example.musictournament.detective.gameplay;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "case_ending_conditions", indexes = {
    @Index(name = "idx_end_cond_case_ver", columnList = "caseId, versionId")
})
public class CaseEndingCondition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long caseId;

    @Column(nullable = false)
    private Long versionId;

    @Column(nullable = false, length = 40)
    private String endingCode;

    @Column(nullable = false, length = 40)
    private String conditionCode;

    @Column(nullable = false, length = 60)
    private String conditionType;

    @Column(nullable = false, length = 300)
    private String publicRuleDescription;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String ruleExpressionJson;

    public CaseEndingCondition() {}

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public void setCaseId(Long caseId) { this.caseId = caseId; }
    public Long getVersionId() { return versionId; }
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    public String getEndingCode() { return endingCode; }
    public void setEndingCode(String endingCode) { this.endingCode = endingCode; }
    public String getConditionCode() { return conditionCode; }
    public void setConditionCode(String conditionCode) { this.conditionCode = conditionCode; }
    public String getConditionType() { return conditionType; }
    public void setConditionType(String conditionType) { this.conditionType = conditionType; }
    public String getPublicRuleDescription() { return publicRuleDescription; }
    public void setPublicRuleDescription(String publicRuleDescription) { this.publicRuleDescription = publicRuleDescription; }
    public String getRuleExpressionJson() { return ruleExpressionJson; }
    public void setRuleExpressionJson(String ruleExpressionJson) { this.ruleExpressionJson = ruleExpressionJson; }
}
