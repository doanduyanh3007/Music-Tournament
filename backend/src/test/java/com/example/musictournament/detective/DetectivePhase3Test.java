package com.example.musictournament.detective;

import com.example.musictournament.detective.ai.AiSchemaValidatorService;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:detective-phase3;DB_CLOSE_DELAY=-1",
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
        "detective.sealed.master-key=test-sealed-master-key-phase3"
})
@AutoConfigureMockMvc
class DetectivePhase3Test {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AiSchemaValidatorService schemaValidator;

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
    void jsonSchemaValidatorRejectsMalformedAiPayload() {
        String invalidStoryJson = "{\"trueScenario\":\"Too short\",\"culpritCharCode\":\"C\"}";
        assertThatThrownBy(() -> schemaValidator.parseAndValidate(invalidStoryJson, "story-architecture.schema.json"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JSON Schema");
    }

    @Test
    void multiStageAiPipelineProducesFullCaseRedactsJobsAndSealsSecrets() throws Exception {
        String adminToken = login("studio-admin", "test-admin-pass");
        String custodianToken = login("sealed-custodian", "test-custodian-pass");

        // 1. Create Draft Case
        String caseBody = json.writeValueAsString(Map.of(
                "title", "Hồ sơ Kho Kiểm Toán Tầng 2",
                "publicDescription", "Tập chứng từ tài chính biến mất trong ca trực tối.",
                "contentType", "ORIGINAL_MYSTERY",
                "difficulty", "HARD"
        ));
        JsonNode created = json.readTree(mvc.perform(post("/api/detective/admin/cases")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(caseBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        long caseId = created.get("summary").get("id").asLong();
        long versionId = created.get("summary").get("currentVersionId").asLong();

        // 2. Execute multi-stage AI pipeline
        String genResp = mvc.perform(post("/api/detective/admin/cases/" + caseId + "/generate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.productionStatus").value("VALIDATING"))
                .andExpect(jsonPath("$.jobs.length()").value(8))
                .andReturn().getResponse().getContentAsString();

        // CRITICAL BLIND MODE CHECK: Admin job logs must redact sealed secrets
        assertThat(genResp)
                .contains("[SEALED_IN_VAULT]")
                .doesNotContain("CHAR-02 đã sử dụng thẻ truy cập dự phòng")
                .doesNotContain("Che giấu khoản thâm hụt tài chính");

        // 3. Verify all Phase 2 artifacts were persisted via backend services
        mvc.perform(get("/api/detective/admin/cases/" + caseId + "/evidence-graph")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(15)))
                .andExpect(jsonPath("$.edges.length()").value(5));

        mvc.perform(get("/api/detective/admin/cases/" + caseId + "/gameplay")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chapters.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.questions.length()").value(2))
                .andExpect(jsonPath("$.challenges.length()").value(2))
                .andExpect(jsonPath("$.endings.length()").value(2));

        // 4. Verify Sealed Vault received Solution, MasterTimeline, EvidenceAnswers, EndingConditions
        String sealedResp = mvc.perform(get("/api/detective/sealed/cases/" + caseId + "/versions/" + versionId)
                        .header("Authorization", "Bearer " + custodianToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode sealedNode = json.readTree(sealedResp);
        assertThat(sealedNode.get("solutionJson").asText()).contains("CHAR-02");
        assertThat(sealedNode.get("masterTimelineJson").asText()).contains("21:15");
        assertThat(sealedNode.get("evidenceAnswersJson").asText()).contains("EVD-03");
        assertThat(sealedNode.get("endingConditions").size()).isEqualTo(2);

        // 5. Verify Difficulty Engine & Research 70/30 overview
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/difficulty/evaluate?apply=true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complexityScore").value(org.hamcrest.Matchers.greaterThan(40)));

        mvc.perform(get("/api/detective/admin/research/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalCount").value(1))
                .andExpect(jsonPath("$.recommendedNextType").value("HISTORICAL_INSPIRATION"));

        // 6. Verify Internal AI endpoints reject public & accept X-Internal-AI-Key
        mvc.perform(post("/internal/ai/research")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Internal\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/internal/ai/research")
                        .header("X-Internal-AI-Key", "test-internal-ai-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Internal\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.premise").isNotEmpty());
    }
}
