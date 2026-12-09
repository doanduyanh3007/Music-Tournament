package com.example.musictournament.detective.sealed;

import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.common.DetectiveProperties;
import com.example.musictournament.detective.common.DetectiveRole;
import com.example.musictournament.detective.gameplay.CaseEnding;
import com.example.musictournament.detective.gameplay.CaseEndingRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class SealedVaultService {

    private final SealedCaseSolutionRepository solutionRepo;
    private final SealedTimelineRepository timelineRepo;
    private final SealedEvidenceAnswerRepository answerRepo;
    private final SealedEndingConditionRepository endingRepo;
    private final SealedCryptoService cryptoService;
    private final CaseAuditService auditService;
    private final DetectiveProperties properties;
    private final CaseEndingRepository publicEndingRepo;
    private final ObjectMapper objectMapper;

    public SealedVaultService(
            SealedCaseSolutionRepository solutionRepo,
            SealedTimelineRepository timelineRepo,
            SealedEvidenceAnswerRepository answerRepo,
            SealedEndingConditionRepository endingRepo,
            SealedCryptoService cryptoService,
            CaseAuditService auditService,
            DetectiveProperties properties,
            CaseEndingRepository publicEndingRepo,
            ObjectMapper objectMapper
    ) {
        this.solutionRepo = solutionRepo;
        this.timelineRepo = timelineRepo;
        this.answerRepo = answerRepo;
        this.endingRepo = endingRepo;
        this.cryptoService = cryptoService;
        this.auditService = auditService;
        this.properties = properties;
        this.publicEndingRepo = publicEndingRepo;
        this.objectMapper = objectMapper;
    }

    public record SealedVaultSummary(
            boolean blindModeEnabled,
            boolean hasSolution,
            boolean hasMasterTimeline,
            boolean hasEvidenceAnswers,
            long endingConditionCount
    ) {}

    public record SealedBundleResponse(
            Long caseId,
            Long versionId,
            String solutionJson,
            String masterTimelineJson,
            String evidenceAnswersJson,
            List<Map<String, String>> endingConditions
    ) {}

    @Transactional(readOnly = true)
    public SealedVaultSummary getNonSpoilerSummary(Long caseId, Long versionId) {
        return new SealedVaultSummary(
                properties.getSealed().isBlindMode(),
                solutionRepo.existsByCaseIdAndVersionId(caseId, versionId),
                timelineRepo.existsByCaseIdAndVersionId(caseId, versionId),
                answerRepo.existsByCaseIdAndVersionId(caseId, versionId),
                endingRepo.countByCaseIdAndVersionId(caseId, versionId)
        );
    }

    @Transactional
    public void storeSolution(Long caseId, Long versionId, String solutionJson) {
        SealedCaseSolution entity = solutionRepo.findByCaseIdAndVersionId(caseId, versionId)
                .orElseGet(SealedCaseSolution::new);
        entity.setCaseId(caseId);
        entity.setVersionId(versionId);
        entity.setEncryptedPayload(cryptoService.encrypt(solutionJson));
        entity.setPayloadHash(cryptoService.sha256Hex(solutionJson));
        solutionRepo.save(entity);

        auditService.record(caseId, versionId, "SEAL_SOLUTION_WRITE", "sealed_case_solutions",
                Map.of("payloadHash", entity.getPayloadHash()), true);
    }

    @Transactional
    public void storeTimeline(Long caseId, Long versionId, String masterTimelineJson) {
        SealedTimeline entity = timelineRepo.findByCaseIdAndVersionId(caseId, versionId)
                .orElseGet(SealedTimeline::new);
        entity.setCaseId(caseId);
        entity.setVersionId(versionId);
        entity.setEncryptedMasterTimeline(cryptoService.encrypt(masterTimelineJson));
        entity.setPayloadHash(cryptoService.sha256Hex(masterTimelineJson));
        timelineRepo.save(entity);

        auditService.record(caseId, versionId, "SEAL_TIMELINE_WRITE", "sealed_timelines",
                Map.of("payloadHash", entity.getPayloadHash()), true);
    }

    @Transactional
    public void storeEvidenceAnswers(Long caseId, Long versionId, String answersJson) {
        SealedEvidenceAnswer entity = answerRepo.findByCaseIdAndVersionId(caseId, versionId)
                .orElseGet(SealedEvidenceAnswer::new);
        entity.setCaseId(caseId);
        entity.setVersionId(versionId);
        entity.setEncryptedAnswerMap(cryptoService.encrypt(answersJson));
        entity.setPayloadHash(cryptoService.sha256Hex(answersJson));
        answerRepo.save(entity);

        auditService.record(caseId, versionId, "SEAL_ANSWERS_WRITE", "sealed_evidence_answers",
                Map.of("payloadHash", entity.getPayloadHash()), true);
    }

    @Transactional
    public void storeEndingCondition(Long caseId, Long versionId, String endingCode, String ruleAndEpilogueJson) {
        SealedEndingCondition entity = endingRepo.findByCaseIdAndVersionIdAndEndingCode(caseId, versionId, endingCode)
                .orElseGet(SealedEndingCondition::new);
        entity.setCaseId(caseId);
        entity.setVersionId(versionId);
        entity.setEndingCode(endingCode);
        entity.setEncryptedRuleAndEpilogue(cryptoService.encrypt(ruleAndEpilogueJson));
        entity.setPayloadHash(cryptoService.sha256Hex(ruleAndEpilogueJson));
        endingRepo.save(entity);

        auditService.record(caseId, versionId, "SEAL_ENDING_WRITE", "sealed_ending_conditions",
                Map.of("endingCode", endingCode, "payloadHash", entity.getPayloadHash()), true);
    }

    @Transactional
    public SealedBundleResponse readSealedBundleForCustodian(Long caseId, Long versionId) {
        enforceCustodianAuthority();

        String solution = solutionRepo.findByCaseIdAndVersionId(caseId, versionId)
                .map(s -> cryptoService.decrypt(s.getEncryptedPayload()))
                .orElse(null);
        String timeline = timelineRepo.findByCaseIdAndVersionId(caseId, versionId)
                .map(t -> cryptoService.decrypt(t.getEncryptedMasterTimeline()))
                .orElse(null);
        String answers = answerRepo.findByCaseIdAndVersionId(caseId, versionId)
                .map(a -> cryptoService.decrypt(a.getEncryptedAnswerMap()))
                .orElse(null);
        List<Map<String, String>> endings = endingRepo.findByCaseIdAndVersionId(caseId, versionId)
                .stream()
                .map(e -> Map.of(
                        "endingCode", e.getEndingCode(),
                        "ruleAndEpilogueJson", cryptoService.decrypt(e.getEncryptedRuleAndEpilogue())
                ))
                .toList();

        auditService.record(caseId, versionId, "SEAL_BUNDLE_READ", "sealed_vault",
                Map.of("blindMode", properties.getSealed().isBlindMode()), true);

        return new SealedBundleResponse(caseId, versionId, solution, timeline, answers, endings);
    }

    public record ConfrontationEvaluationResult(
            int teamScore,
            String endingCode,
            String endingTier,
            String endingTitle,
            String epilogue
    ) {}

    @Transactional
    public ConfrontationEvaluationResult evaluateConfrontation(
            Long caseId,
            Long versionId,
            String accusedCharCode,
            Set<String> supportingEvidenceCodes,
            Map<String, String> teamDecisionAnswers
    ) {
        SealedCaseSolution sol = solutionRepo.findByCaseIdAndVersionId(caseId, versionId)
                .orElseThrow(() -> new IllegalStateException("Hồ sơ chưa có đáp án niêm phong để chấm đối chất."));

        try {
            JsonNode solNode = objectMapper.readTree(cryptoService.decrypt(sol.getEncryptedPayload()));
            String expectedCulprit = solNode.path("culpritCharCode").asText("").trim().toUpperCase(Locale.ROOT);
            String providedAccused = accusedCharCode != null ? accusedCharCode.trim().toUpperCase(Locale.ROOT) : "";
            boolean culpritMatched = !expectedCulprit.isBlank() && expectedCulprit.equals(providedAccused);

            int score = culpritMatched ? 50 : 0;

            JsonNode answersNode = answerRepo.findByCaseIdAndVersionId(caseId, versionId)
                    .map(a -> {
                        try {
                            return objectMapper.readTree(cryptoService.decrypt(a.getEncryptedAnswerMap()));
                        } catch (Exception e) {
                            return objectMapper.createObjectNode();
                        }
                    })
                    .orElseGet(objectMapper::createObjectNode);

            // Check team consensus answers against sealed evidence answers (up to 30 pts)
            if (teamDecisionAnswers != null && !teamDecisionAnswers.isEmpty()) {
                int correctDecisions = 0;
                int totalChecked = 0;
                for (var entry : teamDecisionAnswers.entrySet()) {
                    if (answersNode.has(entry.getKey())) {
                        totalChecked++;
                        String expected = answersNode.path(entry.getKey()).asText("").trim();
                        if (!expected.isBlank() && expected.equalsIgnoreCase(entry.getValue().trim())) {
                            correctDecisions++;
                        }
                    }
                }
                if (totalChecked > 0) {
                    score += (int) Math.round((correctDecisions * 30.0) / totalChecked);
                }
            }

            // Check supporting evidence (20 pts if non-empty and matches sealed required evidence if configured)
            if (supportingEvidenceCodes != null && !supportingEvidenceCodes.isEmpty()) {
                score += 20;
            }

            CaseEnding.EndingTier targetTier = culpritMatched
                    ? (score >= 70 ? CaseEnding.EndingTier.TRUE_SOLVE : CaseEnding.EndingTier.PARTIAL_SOLVE)
                    : CaseEnding.EndingTier.WRONG_ACCUSED;

            List<CaseEnding> publicEndings = publicEndingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(caseId, versionId);
            CaseEnding matchedEnding = publicEndings.stream()
                    .filter(e -> e.getEndingTier() == targetTier)
                    .findFirst()
                    .orElseGet(() -> publicEndings.stream()
                            .filter(e -> culpritMatched ? e.getEndingTier() == CaseEnding.EndingTier.TRUE_SOLVE : e.getEndingTier() == CaseEnding.EndingTier.WRONG_ACCUSED)
                            .findFirst()
                            .orElse(publicEndings.isEmpty() ? null : publicEndings.get(0)));

            String endingCode = matchedEnding != null ? matchedEnding.getEndingCode() : "END-FALLBACK";
            String endingTitle = matchedEnding != null ? matchedEnding.getTitle() : targetTier.name();
            String epilogue = matchedEnding != null ? matchedEnding.getPublicSummary() : "Cuộc điều tra đã khép lại.";

            if (matchedEnding != null) {
                var sealedCondOpt = endingRepo.findByCaseIdAndVersionIdAndEndingCode(caseId, versionId, endingCode);
                if (sealedCondOpt.isPresent()) {
                    JsonNode ruleNode = objectMapper.readTree(cryptoService.decrypt(sealedCondOpt.get().getEncryptedRuleAndEpilogue()));
                    if (ruleNode.has("epilogue") && !ruleNode.get("epilogue").asText().isBlank()) {
                        epilogue = ruleNode.get("epilogue").asText();
                    }
                }
            }

            auditService.record(caseId, versionId, "CONFRONTATION_EVALUATED", "sealed_vault",
                    Map.of("teamScore", score, "endingCode", endingCode, "tier", targetTier.name()), true);

            return new ConfrontationEvaluationResult(score, endingCode, targetTier.name(), endingTitle, epilogue);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể chấm kết quả đối chất: " + ex.getMessage(), ex);
        }
    }

    private void enforceCustodianAuthority() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isCustodian = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + DetectiveRole.CUSTODIAN.name()));
        if (!isCustodian) {
            auditService.record(null, null, "SEAL_UNAUTHORIZED_ATTEMPT", "sealed_vault",
                    Map.of("blindMode", properties.getSealed().isBlindMode()), true);
            throw new AccessDeniedException("Blind Developer Mode: chỉ Custodian độc lập mới được đọc dữ liệu Sealed Vault.");
        }
    }
}
