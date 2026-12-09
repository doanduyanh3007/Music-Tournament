package com.example.musictournament.detective;

import com.example.musictournament.detective.cases.CaseVersionRepository;
import com.example.musictournament.detective.cases.DetectiveCaseRepository;
import com.example.musictournament.detective.cases.ProductionStatus;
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
        "spring.datasource.url=jdbc:h2:mem:detective-phase2;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.h2.console.enabled=false",
        "detective.seed.enabled=true",
        "detective.seed.admin-password=test-admin-pass",
        "detective.seed.reviewer-password=test-reviewer-pass",
        "detective.seed.custodian-password=test-custodian-pass",
        "detective.seed.player-password=test-player-pass"
})
@AutoConfigureMockMvc
class DetectivePhase2IntegrationTest {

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
    void fullCaseEditorLifecycleEvidenceGraphAndVersionCloning() throws Exception {
        String adminToken = login("studio-admin", "test-admin-pass");
        String reviewerToken = login("case-reviewer", "test-reviewer-pass");

        // 1. Create Case
        String caseBody = json.writeValueAsString(Map.of(
                "title", "Bí ẩn Phòng Nhạc Cổ",
                "publicDescription", "Nhạc trưởng gục ngã trong phòng cách âm.",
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
        long v1Id = created.get("summary").get("currentVersionId").asLong();

        // 2. Characters & Relationships
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/characters")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "charCode", "CHAR-01",
                                "name", "Lê Minh",
                                "roleType", "SUSPECT",
                                "occupation", "Violinist",
                                "publicBio", "Thành viên dàn nhạc 10 năm",
                                "alibiSummary", "Khai ở hành lang tầng 2 lúc 21:00"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.charCode").value("CHAR-01"));

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/characters")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "charCode", "CHAR-02",
                                "name", "Trần Lan",
                                "roleType", "WITNESS",
                                "publicBio", "Bảo vệ ca tối"
                        ))))
                .andExpect(status().isCreated());

        // Self relationship rejected
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/relationships")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "fromCharCode", "CHAR-01",
                                "toCharCode", "CHAR-01",
                                "relationType", "RIVAL",
                                "publicDescription", "Invalid"
                        ))))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/relationships")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "fromCharCode", "CHAR-01",
                                "toCharCode", "CHAR-02",
                                "relationType", "COWORKER",
                                "publicDescription", "Cùng làm tại nhà hát"
                        ))))
                .andExpect(status().isCreated());

        // 3. Documents & Evidence
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/documents")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "docCode", "DOC-01",
                                "docType", "CAMERA_LOG",
                                "title", "Nhật ký thẻ từ tầng 2",
                                "contentBody", "21:03 thẻ CHAR-01 mở cửa phòng thu.",
                                "publicVisible", true
                        ))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/evidence")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "evidenceCode", "EVD-01",
                                "docCode", "DOC-01",
                                "title", "Log thẻ từ mâu thuẫn lời khai",
                                "purpose", "CREATE_CONTRADICTION",
                                "summary", "Bác bỏ alibi của CHAR-01 ở hành lang lúc 21:00.",
                                "redHerring", false
                        ))))
                .andExpect(status().isCreated());

        // 4. Timeline & Hypothesis
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/timelines")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "eventCode", "EVT-01",
                                "sequenceOrder", 1,
                                "timeLabel", "21:03",
                                "title", "Mở cửa phòng thu",
                                "description", "Thẻ từ CHAR-01 quẹt tại cửa phòng thu.",
                                "sourceDocCode", "DOC-01",
                                "disputed", true
                        ))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/hypotheses")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "hypothesisCode", "HYP-01",
                                "title", "CHAR-01 vào phòng thu trước khi ngắt điện",
                                "description", "Dữ liệu thẻ từ khớp với thời điểm gây án.",
                                "suspectCharCode", "CHAR-01",
                                "competingHypothesis", true
                        ))))
                .andExpect(status().isCreated());

        // 5. Gameplay (Chapters, Attach Doc, Question, Challenge, Ending, EndingCondition)
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/chapters")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "chapterCode", "CH-01",
                                "chapterOrder", 1,
                                "title", "Hiện trường & Thẻ từ",
                                "briefing", "Kiểm tra nhật ký ra vào tầng 2."
                        ))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/chapters/CH-01/documents")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("docCode", "DOC-01", "unlockOrder", 1))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/questions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "chapterCode", "CH-01",
                                "questionCode", "QST-01",
                                "prompt", "Ai đã quẹt thẻ phòng thu lúc 21:03?",
                                "questionType", "SUSPECT_ACCUSATION",
                                "maxPoints", 20
                        ))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/challenges")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "chapterCode", "CH-01",
                                "challengeCode", "CHL-01",
                                "title", "Chỉ ra mâu thuẫn Alibi",
                                "challengeType", "CONTRADICTION_HUNT"
                        ))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/endings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "endingCode", "END-01",
                                "title", "Bản giao hưởng khép lại",
                                "endingTier", "TRUE_SOLVE",
                                "publicSummary", "Đội điều tra xác định chính xác người ra vào phòng thu."
                        ))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/ending-conditions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "endingCode", "END-01",
                                "conditionType", "REQUIRED_CHALLENGE",
                                "publicRuleDescription", "Hoàn thành thử thách CHL-01"
                        ))))
                .andExpect(status().isCreated());

        // 6. Evidence Graph creation + validation
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/evidence-graph/relations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "sourceNodeType", "EVIDENCE",
                                "sourceNodeCode", "EVD-01",
                                "targetNodeType", "HYPOTHESIS",
                                "targetNodeCode", "HYP-01",
                                "relationType", "SUPPORTS",
                                "rationale", "Log thẻ từ chứng minh CHAR-01 có mặt tại phòng thu.",
                                "proofDocCode", "DOC-01"
                        ))))
                .andExpect(status().isCreated());

        // Invalid node code rejected
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/evidence-graph/relations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "sourceNodeType", "EVIDENCE",
                                "sourceNodeCode", "EVD-999",
                                "targetNodeType", "HYPOTHESIS",
                                "targetNodeCode", "HYP-01",
                                "relationType", "SUPPORTS",
                                "rationale", "Invalid",
                                "proofDocCode", "DOC-01"
                        ))))
                .andExpect(status().isBadRequest());

        // Reviewer can read graph & gameplay, cannot mutate characters
        mvc.perform(get("/api/detective/admin/cases/" + caseId + "/evidence-graph")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes.length()").value(7))
                .andExpect(jsonPath("$.edges.length()").value(1));

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/characters")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Blocked",
                                "roleType", "WITNESS",
                                "publicBio", "No"
                        ))))
                .andExpect(status().isForbidden());

        // 7. Lock v1.0 & clone into v1.1
        var v1 = versionRepo.findById(v1Id).orElseThrow();
        v1.setImmutable(true);
        v1.setStatus(ProductionStatus.PUBLISHED);
        versionRepo.save(v1);

        // Editing locked v1.0 blocked
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/characters")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Illegal Edit",
                                "roleType", "WITNESS",
                                "publicBio", "Should fail"
                        ))))
                .andExpect(status().isBadRequest());

        // Create v1.1 and verify all Phase 2 content was cloned
        JsonNode v11 = json.readTree(mvc.perform(post("/api/detective/admin/cases/" + caseId + "/versions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "majorUpdate", false,
                                "versionTag", "Editorial Polish",
                                "changeReason", "Mở rộng lời khai"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        long v11Id = v11.get("id").asLong();
        assertThat(v11Id).isNotEqualTo(v1Id);

        mvc.perform(get("/api/detective/admin/cases/" + caseId + "/evidence-graph?versionId=" + v11Id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes.length()").value(7))
                .andExpect(jsonPath("$.edges.length()").value(1));

        mvc.perform(get("/api/detective/admin/cases/" + caseId + "/gameplay?versionId=" + v11Id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chapters.length()").value(1))
                .andExpect(jsonPath("$.chapterDocuments.length()").value(1))
                .andExpect(jsonPath("$.questions.length()").value(1))
                .andExpect(jsonPath("$.challenges.length()").value(1))
                .andExpect(jsonPath("$.endings.length()").value(1))
                .andExpect(jsonPath("$.endingConditions.length()").value(1));
    }
}
