package com.example.musictournament.detective;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:detective-phase4;DB_CLOSE_DELAY=-1",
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
        "detective.sealed.master-key=test-sealed-master-key-phase4"
})
@AutoConfigureMockMvc
class DetectivePhase4Test {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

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
    void validationGateBlocksBrokenCaseAndEnforcesNonSpoilerReviewWorkflow() throws Exception {
        String adminToken = login("studio-admin", "test-admin-pass");
        String reviewerToken = login("case-reviewer", "test-reviewer-pass");

        // 1. Empty draft case must fail validation with CRITICAL issues
        JsonNode emptyCreated = json.readTree(mvc.perform(post("/api/detective/admin/cases")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "title", "Vụ án Rỗng",
                                "publicDescription", "Chưa có dữ liệu.",
                                "contentType", "ORIGINAL_MYSTERY",
                                "difficulty", "EASY"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        long emptyCaseId = emptyCreated.get("summary").get("id").asLong();

        JsonNode failedVal = json.readTree(mvc.perform(post("/api/detective/admin/cases/" + emptyCaseId + "/validate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BLOCKED"))
                .andExpect(jsonPath("$.readyForReview").value(false))
                .andExpect(jsonPath("$.criticalCount").value(org.hamcrest.Matchers.greaterThan(0)))
                .andReturn().getResponse().getContentAsString());

        // Cannot manually resolve a CRITICAL issue
        long firstCritId = -1;
        for (JsonNode iss : failedVal.get("issues")) {
            if ("CRITICAL".equals(iss.get("severity").asText())) {
                firstCritId = iss.get("id").asLong();
                break;
            }
        }
        assertThat(firstCritId).isPositive();

        mvc.perform(post("/api/detective/admin/cases/" + emptyCaseId + "/validation/issues/" + firstCritId + "/resolve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("resolutionNote", "Attempt bypass"))))
                .andExpect(status().isBadRequest());

        // Cannot submit blocked case to Review Queue
        mvc.perform(post("/api/detective/admin/cases/" + emptyCaseId + "/submit-review")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // 2. Create complete AI-produced case, run 5-persona Playtest + Full Validation
        JsonNode aiCreated = json.readTree(mvc.perform(post("/api/detective/admin/cases")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "title", "Hồ sơ Kiểm Toán Đêm",
                                "publicDescription", "Bí ẩn mất chứng từ tại kho lưu trữ tầng 2.",
                                "contentType", "ORIGINAL_MYSTERY",
                                "difficulty", "NORMAL"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        long caseId = aiCreated.get("summary").get("id").asLong();

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/generate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isAccepted());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/simulate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAllPersonas").value(true))
                .andExpect(jsonPath("$.humanPlaytestRequired").value(true))
                .andExpect(jsonPath("$.runs.length()").value(5));

        JsonNode passedVal = json.readTree(mvc.perform(post("/api/detective/admin/cases/" + caseId + "/validate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.structuralPassed").value(true))
                .andExpect(jsonPath("$.securityPassed").value(true))
                .andExpect(jsonPath("$.agents.length()").value(5))
                .andReturn().getResponse().getContentAsString());

        // Resolve any HIGH issues if present (in normal blueprint there should be 0 HIGH/CRITICAL)
        assertThat(passedVal.get("criticalCount").asInt()).isZero();
        assertThat(passedVal.get("highCount").asInt()).isZero();
        assertThat(passedVal.get("readyForReview").asBoolean()).isTrue();

        // 3. Submit to Review Queue & inspect non-spoiler payload as REVIEWER
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/submit-review")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productionStatus").value("READY_FOR_REVIEW"));

        String queueJson = mvc.perform(get("/api/detective/admin/review-queue")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].caseId").value(caseId))
                .andReturn().getResponse().getContentAsString();

        // Blind Mode: Review Queue must NEVER expose secret solution/epilogue/culprit
        assertThat(queueJson)
                .doesNotContain("CHAR-02 đã sử dụng thẻ truy cập dự phòng")
                .doesNotContain("Che giấu khoản thâm hụt tài chính")
                .doesNotContain("CHAR-02 thừa nhận đã dùng thẻ phụ");

        // 4. Reviewer requests revision -> REVISING -> revalidate -> submit -> approve -> APPROVED
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/revision")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("comment", "Kiểm tra lại lời mở đầu chặng 1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productionStatus").value("REVISING"));

        mvc.perform(post("/internal/ai/revise?caseId=" + caseId)
                        .header("X-Internal-AI-Key", "test-internal-ai-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readyForReview").value(true));

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/submit-review")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/approve")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("comment", "Đạt chuẩn phát hành"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productionStatus").value("APPROVED"));
    }
}
