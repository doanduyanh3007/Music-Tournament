package com.example.musictournament.detective.validation;

import com.example.musictournament.detective.cases.*;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.simulation.PlaytestSimulationService;
import com.example.musictournament.detective.validation.CaseValidationIssue.IssueSeverity;
import com.example.musictournament.detective.validation.CaseValidationRun.ValidationRunStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ValidationOrchestratorService {

    private final CaseValidationRunRepository runRepo;
    private final CaseValidationIssueRepository issueRepo;
    private final CaseValidationAgentRepository agentRepo;
    private final CaseQualityReportRepository qualityReportRepo;
    private final StructuralValidatorService structuralValidator;
    private final LogicalAuditorService logicalAuditor;
    private final PlaytestSimulationService simulationService;
    private final CaseVersionGuardService versionGuard;
    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionRepository versionRepo;
    private final CaseAuditService auditService;
    private final ObjectMapper objectMapper;

    public ValidationOrchestratorService(
            CaseValidationRunRepository runRepo,
            CaseValidationIssueRepository issueRepo,
            CaseValidationAgentRepository agentRepo,
            CaseQualityReportRepository qualityReportRepo,
            StructuralValidatorService structuralValidator,
            LogicalAuditorService logicalAuditor,
            PlaytestSimulationService simulationService,
            CaseVersionGuardService versionGuard,
            DetectiveCaseRepository caseRepo,
            CaseVersionRepository versionRepo,
            CaseAuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.runRepo = runRepo;
        this.issueRepo = issueRepo;
        this.agentRepo = agentRepo;
        this.qualityReportRepo = qualityReportRepo;
        this.structuralValidator = structuralValidator;
        this.logicalAuditor = logicalAuditor;
        this.simulationService = simulationService;
        this.versionGuard = versionGuard;
        this.caseRepo = caseRepo;
        this.versionRepo = versionRepo;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public record IssueDto(
            Long id,
            String agentRole,
            IssueSeverity severity,
            String category,
            String targetRef,
            String message,
            String suggestion,
            boolean resolved,
            String resolutionNote,
            Instant createdAt
    ) {}

    public record AgentVerdictDto(
            Long id,
            CaseValidationAgent.AuditorRole agentName,
            String verdict,
            String reportJson,
            Instant executedAt
    ) {}

    public record QualityReportDto(
            Long id,
            Long validationRunId,
            boolean readyForReview,
            String summaryJson,
            Instant createdAt
    ) {}

    public record ValidationReportDto(
            Long caseId,
            Long versionId,
            Long runId,
            ValidationRunStatus status,
            boolean structuralPassed,
            boolean securityPassed,
            boolean logicalPassed,
            boolean simulationCompleted,
            boolean readyForReview,
            int criticalCount,
            int highCount,
            int mediumCount,
            int lowCount,
            List<AgentVerdictDto> agents,
            List<IssueDto> issues,
            QualityReportDto qualityReport
    ) {}

    @Transactional
    public ValidationReportDto runFullValidation(Long caseId, Long versionId) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        DetectiveCase dc = ctx.detectiveCase();
        CaseVersion version = ctx.version();
        Long verId = version.getId();

        dc.setProductionStatus(ProductionStatus.VALIDATING);
        caseRepo.save(dc);

        CaseValidationRun run = new CaseValidationRun();
        run.setCaseId(caseId);
        run.setVersionId(verId);
        run.setRunType("FULL");
        run.setStartedAt(Instant.now());
        run = runRepo.save(run);

        var structRes = structuralValidator.validate(dc, verId);
        var agentResults = logicalAuditor.runAllFiveAuditors(caseId, verId);

        List<CaseValidationIssue> savedIssues = new ArrayList<>();
        for (var draft : structRes.issues()) {
            savedIssues.add(saveIssue(run.getId(), caseId, verId, draft));
        }

        List<CaseValidationAgent> savedAgents = new ArrayList<>();
        for (var ar : agentResults) {
            CaseValidationAgent agent = new CaseValidationAgent();
            agent.setValidationRunId(run.getId());
            agent.setAgentName(ar.role());
            agent.setVerdict(ar.verdict());
            agent.setReportJson(ar.reportJson());
            savedAgents.add(agentRepo.save(agent));

            for (var draft : ar.issues()) {
                savedIssues.add(saveIssue(run.getId(), caseId, verId, draft));
            }
        }

        var simSummary = simulationService.getSimulationSummary(caseId, verId);
        if (!simSummary.completedAllPersonas()) {
            simSummary = simulationService.runAllPersonas(caseId, verId);
        }

        boolean logicalPassed = savedIssues.stream()
                .filter(i -> !isStructuralOrSecurity(i.getAgentRole()))
                .noneMatch(i -> !i.isResolved() && (i.getSeverity() == IssueSeverity.CRITICAL || i.getSeverity() == IssueSeverity.HIGH));

        int crit = countUnresolved(savedIssues, IssueSeverity.CRITICAL);
        int high = countUnresolved(savedIssues, IssueSeverity.HIGH);
        int med = countUnresolved(savedIssues, IssueSeverity.MEDIUM);
        int low = countUnresolved(savedIssues, IssueSeverity.LOW);

        boolean gatePassed = structRes.structuralPassed()
                && structRes.securityPassed()
                && crit == 0
                && high == 0
                && simSummary.completedAllPersonas();

        run.setStructuralPassed(structRes.structuralPassed());
        run.setSecurityPassed(structRes.securityPassed());
        run.setLogicalPassed(logicalPassed);
        run.setCriticalCount(crit);
        run.setHighCount(high);
        run.setMediumCount(med);
        run.setLowCount(low);
        run.setStatus(crit > 0 ? ValidationRunStatus.BLOCKED : (gatePassed ? ValidationRunStatus.PASSED : ValidationRunStatus.FAILED));
        run.setFinishedAt(Instant.now());
        run = runRepo.save(run);

        CaseQualityReport report = new CaseQualityReport();
        report.setCaseId(caseId);
        report.setVersionId(verId);
        report.setValidationRunId(run.getId());
        report.setReadyForReview(gatePassed);
        report.setSummaryJson(buildQualitySummaryJson(run, simSummary, gatePassed));
        report = qualityReportRepo.save(report);

        dc.setValidationStatus(crit > 0 ? ValidationStatus.BLOCKED : (gatePassed ? ValidationStatus.PASSED : ValidationStatus.FAILED));
        caseRepo.save(dc);

        version.setValidationSummary(String.format("Run #%d: %s (C=%d, H=%d, M=%d, L=%d)",
                run.getId(), run.getStatus(), crit, high, med, low));
        versionRepo.save(version);

        auditService.record(caseId, verId, "VALIDATION_RUN_COMPLETED", "case_validation_runs",
                Map.of("runId", run.getId(), "status", run.getStatus().name(), "readyForReview", gatePassed), false);

        return assembleReport(caseId, verId, run, savedAgents, savedIssues, simSummary.completedAllPersonas(), report);
    }

    @Transactional(readOnly = true)
    public ValidationReportDto getLatestValidation(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        CaseValidationRun run = runRepo.findTopByCaseIdAndVersionIdOrderByStartedAtDescIdDesc(caseId, verId)
                .orElse(null);
        if (run == null) {
            return new ValidationReportDto(caseId, verId, null, null, false, false, false, false, false,
                    0, 0, 0, 0, List.of(), List.of(), null);
        }
        var agents = agentRepo.findByValidationRunIdOrderByIdAsc(run.getId());
        var issues = issueRepo.findByValidationRunIdOrderBySeverityAscIdAsc(run.getId());
        var sim = simulationService.getSimulationSummary(caseId, verId);
        var report = qualityReportRepo.findTopByCaseIdAndVersionIdOrderByCreatedAtDescIdDesc(caseId, verId).orElse(null);

        boolean ready = computeGate(run, issues, sim.completedAllPersonas());
        return assembleReport(caseId, verId, run, agents, issues, sim.completedAllPersonas(), report, ready);
    }

    @Transactional
    public IssueDto resolveIssue(Long caseId, Long issueId, String resolutionNote) {
        CaseValidationIssue issue = issueRepo.findById(issueId)
                .filter(i -> i.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vấn đề kiểm định #" + issueId));
        versionGuard.requireEditableVersion(caseId, issue.getVersionId());

        if (issue.getSeverity() == IssueSeverity.CRITICAL) {
            throw new IllegalStateException("Lỗi CRITICAL chặn phát hành, không thể đánh dấu bỏ qua thủ công. Hãy sửa dữ liệu gốc và chạy lại Validation.");
        }
        if (resolutionNote == null || resolutionNote.isBlank()) {
            throw new IllegalArgumentException("Phải nhập giải trình xử lý khi đánh dấu resolved.");
        }

        issue.setResolved(true);
        issue.setResolutionNote(resolutionNote.trim());
        issue = issueRepo.save(issue);

        // Recompute unresolved counts on the run + quality report
        CaseValidationRun run = runRepo.findById(issue.getValidationRunId()).orElseThrow();
        List<CaseValidationIssue> allIssues = issueRepo.findByValidationRunIdOrderBySeverityAscIdAsc(run.getId());
        run.setCriticalCount(countUnresolved(allIssues, IssueSeverity.CRITICAL));
        run.setHighCount(countUnresolved(allIssues, IssueSeverity.HIGH));
        run.setMediumCount(countUnresolved(allIssues, IssueSeverity.MEDIUM));
        run.setLowCount(countUnresolved(allIssues, IssueSeverity.LOW));

        var sim = simulationService.getSimulationSummary(caseId, issue.getVersionId());
        boolean gatePassed = computeGate(run, allIssues, sim.completedAllPersonas());
        run.setStatus(run.getCriticalCount() > 0 ? ValidationRunStatus.BLOCKED
                : (gatePassed ? ValidationRunStatus.PASSED : ValidationRunStatus.FAILED));
        runRepo.save(run);

        qualityReportRepo.findTopByCaseIdAndVersionIdOrderByCreatedAtDescIdDesc(caseId, issue.getVersionId())
                .ifPresent(rep -> {
                    rep.setReadyForReview(gatePassed);
                    rep.setSummaryJson(buildQualitySummaryJson(run, sim, gatePassed));
                    qualityReportRepo.save(rep);
                });

        DetectiveCase dc = caseRepo.findById(caseId).orElseThrow();
        dc.setValidationStatus(run.getCriticalCount() > 0 ? ValidationStatus.BLOCKED
                : (gatePassed ? ValidationStatus.PASSED : ValidationStatus.FAILED));
        caseRepo.save(dc);

        auditService.record(caseId, issue.getVersionId(), "VALIDATION_ISSUE_RESOLVED", "case_validation_issues",
                Map.of("issueId", issueId, "severity", issue.getSeverity().name()), false);

        return toIssueDto(issue);
    }

    private boolean computeGate(CaseValidationRun run, List<CaseValidationIssue> issues, boolean simCompleted) {
        int crit = countUnresolved(issues, IssueSeverity.CRITICAL);
        int high = countUnresolved(issues, IssueSeverity.HIGH);
        return run.isStructuralPassed() && run.isSecurityPassed() && crit == 0 && high == 0 && simCompleted;
    }

    private CaseValidationIssue saveIssue(Long runId, Long caseId, Long verId, StructuralValidatorService.IssueDraft d) {
        CaseValidationIssue issue = new CaseValidationIssue();
        issue.setValidationRunId(runId);
        issue.setCaseId(caseId);
        issue.setVersionId(verId);
        issue.setAgentRole(d.agentRole());
        issue.setSeverity(d.severity());
        issue.setCategory(d.category());
        issue.setTargetRef(d.targetRef());
        issue.setMessage(d.message());
        issue.setSuggestion(d.suggestion());
        issue.setResolved(false);
        return issueRepo.save(issue);
    }

    private int countUnresolved(List<CaseValidationIssue> issues, IssueSeverity severity) {
        return (int) issues.stream()
                .filter(i -> !i.isResolved() && i.getSeverity() == severity)
                .count();
    }

    private boolean isStructuralOrSecurity(String role) {
        return "STRUCTURAL_VALIDATOR".equals(role) || "SECURITY_VALIDATOR".equals(role);
    }

    private String buildQualitySummaryJson(
            CaseValidationRun run,
            PlaytestSimulationService.SimulationSummaryDto sim,
            boolean gatePassed
    ) {
        try {
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("structuralPassed", run.isStructuralPassed());
            summary.put("securityPassed", run.isSecurityPassed());
            summary.put("logicalPassed", run.isLogicalPassed());
            summary.put("criticalUnresolved", run.getCriticalCount());
            summary.put("highUnresolved", run.getHighCount());
            summary.put("mediumUnresolved", run.getMediumCount());
            summary.put("lowUnresolved", run.getLowCount());
            summary.put("simulationCompleted", sim.completedAllPersonas());
            summary.put("averageCompletionRate", sim.averageCompletionRate());
            summary.put("maxGuessRiskScore", sim.maxGuessRiskScore());
            summary.put("humanPlaytestRequired", true);
            summary.put("readyForReview", gatePassed);
            return objectMapper.writeValueAsString(summary);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private ValidationReportDto assembleReport(
            Long caseId, Long verId, CaseValidationRun run,
            List<CaseValidationAgent> agents, List<CaseValidationIssue> issues,
            boolean simCompleted, CaseQualityReport report
    ) {
        boolean ready = report != null && report.isReadyForReview();
        return assembleReport(caseId, verId, run, agents, issues, simCompleted, report, ready);
    }

    private ValidationReportDto assembleReport(
            Long caseId, Long verId, CaseValidationRun run,
            List<CaseValidationAgent> agents, List<CaseValidationIssue> issues,
            boolean simCompleted, CaseQualityReport report, boolean ready
    ) {
        return new ValidationReportDto(
                caseId, verId, run.getId(), run.getStatus(),
                run.isStructuralPassed(), run.isSecurityPassed(), run.isLogicalPassed(),
                simCompleted, ready,
                run.getCriticalCount(), run.getHighCount(), run.getMediumCount(), run.getLowCount(),
                agents.stream().map(a -> new AgentVerdictDto(a.getId(), a.getAgentName(), a.getVerdict(), a.getReportJson(), a.getExecutedAt())).toList(),
                issues.stream().map(this::toIssueDto).toList(),
                report != null ? new QualityReportDto(report.getId(), report.getValidationRunId(), report.isReadyForReview(), report.getSummaryJson(), report.getCreatedAt()) : null
        );
    }

    private IssueDto toIssueDto(CaseValidationIssue i) {
        return new IssueDto(i.getId(), i.getAgentRole(), i.getSeverity(), i.getCategory(),
                i.getTargetRef(), i.getMessage(), i.getSuggestion(), i.isResolved(), i.getResolutionNote(), i.getCreatedAt());
    }
}
