package com.example.musictournament.detective;

import com.example.musictournament.detective.cases.CaseVersionRepository;
import com.example.musictournament.detective.cases.DetectiveCase;
import com.example.musictournament.detective.cases.DetectiveCaseRepository;
import com.example.musictournament.detective.cases.ProductionStatus;
import com.example.musictournament.detective.cases.PublicationStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:detective-phase1;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.h2.console.enabled=false",
        "detective.seed.enabled=true",
        "detective.seed.admin-password=test-admin-pass",
        "detective.seed.reviewer-password=test-reviewer-pass",
        "detective.seed.custodian-password=test-custodian-pass",
        "detective.seed.player-password=test-player-pass",
        "detective.security.internal-ai-key=test-internal-ai-key",
        "detective.sealed.master-key=test-sealed-master-key-12345"
})
@AutoConfigureMockMvc
class DetectivePhase1IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DetectiveCaseRepository caseRepo;
    @Autowired CaseVersionRepository versionRepo;

    private String login(String username, String password) throws Exception {
        String body = json.writeValueAsString(Map.of("identifier", username, "password", password));
        String resp = mvc.perform(post("/api/detective/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(resp).get("token").asText();
    }

    @Test
    void enforcesRbacSealedVaultAndInternalAiBoundaries() throws Exception {
        // Unauthenticated requests blocked
        mvc.perform(get("/api/detective/admin/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/ai/health")).andExpect(status().isUnauthorized());

        String playerToken = login("detective-player", "test-player-pass");
        String reviewerToken = login("case-reviewer", "test-reviewer-pass");
        String adminToken = login("studio-admin", "test-admin-pass");
        String custodianToken = login("sealed-custodian", "test-custodian-pass");

        // Player cannot access admin or sealed vault
        mvc.perform(get("/api/detective/admin/dashboard")
                        .header("Authorization", "Bearer " + playerToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/detective/sealed/cases/1/versions/1")
                        .header("Authorization", "Bearer " + playerToken))
                .andExpect(status().isForbidden());

        // Reviewer can read dashboard, cannot create case
        mvc.perform(get("/api/detective/admin/dashboard")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isOk());

        String originalCaseBody = json.writeValueAsString(Map.of(
                "title", "Án mạng Thư viện Đêm",
                "publicDescription", "Thủ thư biến mất sau giờ đóng cửa.",
                "contentType", "ORIGINAL_MYSTERY",
                "difficulty", "HARD"
        ));
        mvc.perform(post("/api/detective/admin/cases")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(originalCaseBody))
                .andExpect(status().isForbidden());

        // Admin creates Original case
        String createdJson = mvc.perform(post("/api/detective/admin/cases")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(originalCaseBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode created = json.readTree(createdJson);
        long caseId = created.get("summary").get("id").asLong();
        long versionId = created.get("summary").get("currentVersionId").asLong();
        assertThat(created.get("summary").get("currentVersionNumber").asText()).isEqualTo("1.0");
        assertThat(created.get("summary").get("productionStatus").asText()).isEqualTo("DRAFT");

        // Admin CANNOT read Sealed Vault (Blind Developer Mode)
        mvc.perform(get("/api/detective/sealed/cases/" + caseId + "/versions/" + versionId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // Custodian seals solution and reads it back
        String sealBody = json.writeValueAsString(Map.of(
                "versionId", versionId,
                "solutionJson", "{\"culprit\":\"CHAR-02\",\"motive\":\"Hidden ledger\"}"
        ));
        mvc.perform(post("/api/detective/sealed/cases/" + caseId + "/seal")
                        .header("Authorization", "Bearer " + custodianToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sealBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.hasSolution").value(true));

        mvc.perform(get("/api/detective/sealed/cases/" + caseId + "/versions/" + versionId)
                        .header("Authorization", "Bearer " + custodianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solutionJson").value("{\"culprit\":\"CHAR-02\",\"motive\":\"Hidden ledger\"}"));

        // Admin detail shows sealedStatus=true without exposing culprit anywhere
        String adminDetail = mvc.perform(get("/api/detective/admin/cases/" + caseId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sealedStatus.hasSolution").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(adminDetail).doesNotContain("CHAR-02").doesNotContain("Hidden ledger");

        // Audit logs record sealed access
        mvc.perform(get("/api/detective/admin/cases/" + caseId + "/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sealedAccess").value(true));

        // Internal AI endpoint works only with X-Internal-AI-Key
        mvc.perform(get("/internal/ai/health")
                        .header("X-Internal-AI-Key", "test-internal-ai-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ready"));
    }

    @Test
    void enforcesHistoricalSourcesVersionImmutabilityAndPlayerPublicationFilter() throws Exception {
        String adminToken = login("studio-admin", "test-admin-pass");

        // Historical case without sources must fail
        String missingSourceBody = json.writeValueAsString(Map.of(
                "title", "Vụ mất tích 1920",
                "publicDescription", "Lấy cảm hứng từ hồ sơ công khai.",
                "contentType", "HISTORICAL_INSPIRATION",
                "difficulty", "NORMAL"
        ));
        mvc.perform(post("/api/detective/admin/cases")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingSourceBody))
                .andExpect(status().isBadRequest());

        // Historical case with public source succeeds
        String historicalBody = json.writeValueAsString(Map.of(
                "title", "Hồ sơ Cảng Biển 1924",
                "publicDescription", "Điều tra tàu hàng biến mất dựa trên hồ sơ tòa án công khai.",
                "contentType", "HISTORICAL_INSPIRATION",
                "difficulty", "NORMAL",
                "sources", List.of(Map.of(
                        "sourceTitle", "Public Maritime Court Archive 1924",
                        "sourceUrl", "https://example.org/archives/1924",
                        "authorOrAgency", "Maritime Archive",
                        "publishedDate", "1924-11-02",
                        "licenseNote", "Public Domain",
                        "usedInformationSummary", "Bối cảnh thời tiết và danh sách thủy thủ đoàn."
                ))
        ));
        String createdJson = mvc.perform(post("/api/detective/admin/cases")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(historicalBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long caseId = json.readTree(createdJson).get("summary").get("id").asLong();

        // Draft case is hidden from Player API
        mvc.perform(get("/api/detective/cases/" + caseId))
                .andExpect(status().isNotFound());

        // Simulate published immutable version and verify direct edit is blocked
        DetectiveCase entity = caseRepo.findById(caseId).orElseThrow();
        entity.setProductionStatus(ProductionStatus.PUBLISHED);
        entity.setPublicationStatus(PublicationStatus.PUBLISHED);
        entity.setPublishedVersionId(entity.getCurrentVersionId());
        caseRepo.save(entity);

        var v1 = versionRepo.findById(entity.getCurrentVersionId()).orElseThrow();
        v1.setImmutable(true);
        v1.setStatus(ProductionStatus.PUBLISHED);
        versionRepo.save(v1);

        // Player API now returns published case
        mvc.perform(get("/api/detective/cases/" + caseId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.title").value("Hồ sơ Cảng Biển 1924"));

        // Direct edit on published version is rejected
        String updateBody = json.writeValueAsString(Map.of(
                "title", "Sửa trái phép",
                "publicDescription", "Mô tả mới",
                "contentType", "HISTORICAL_INSPIRATION",
                "difficulty", "NORMAL"
        ));
        mvc.perform(put("/api/detective/admin/cases/" + caseId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isBadRequest());

        // Creating new version v1.1 unlocks draft editing while keeping publishedVersionId intact
        String newVerBody = json.writeValueAsString(Map.of(
                "majorUpdate", false,
                "versionTag", "Bug Fix",
                "changeReason", "Bổ sung tài liệu dẫn chứng",
                "changeSummary", "Tạo nhánh v1.1"
        ));
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/versions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newVerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNumber").value("1.1"))
                .andExpect(jsonPath("$.immutable").value(false));

        // Dashboard metrics reflect created cases accurately
        mvc.perform(get("/api/detective/admin/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCases").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.historicalCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }
}
