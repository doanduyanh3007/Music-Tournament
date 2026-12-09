package com.example.musictournament.detective;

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
        "spring.datasource.url=jdbc:h2:mem:detective-phase5;DB_CLOSE_DELAY=-1",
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
        "detective.sealed.master-key=test-sealed-master-key-phase5"
})
@AutoConfigureMockMvc
class DetectivePhase5Test {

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
    void fullReleaseRollbackAndCooperativeMultiplayerEndToEnd() throws Exception {
        String adminToken = login("studio-admin", "test-admin-pass");
        String reviewerToken = login("case-reviewer", "test-reviewer-pass");

        // 1. Create, AI-generate, simulate, validate, submit, approve, publish v1.0
        JsonNode created = json.readTree(mvc.perform(post("/api/detective/admin/cases")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "title", "Hồ sơ Kiểm Toán Đêm Cuối",
                                "publicDescription", "Vụ đánh tráo chứng từ tại phòng lưu trữ.",
                                "contentType", "ORIGINAL_MYSTERY",
                                "difficulty", "NORMAL"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        long caseId = created.get("summary").get("id").asLong();
        long v1Id = created.get("summary").get("currentVersionId").asLong();

        // Cannot publish before approval
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/publish")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/generate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/simulate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/validate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readyForReview").value(true));
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/submit-review")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/approve")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("comment", "Approved v1.0"))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/publish")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicationStatus").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedVersionId").value(v1Id));

        // 2. Player API exposes published case & chapters without leaking sealed truth
        String playerCaseJson = mvc.perform(get("/api/detective/cases/" + caseId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.characters.length()").value(4))
                .andReturn().getResponse().getContentAsString();
        assertThat(playerCaseJson)
                .doesNotContain("CHAR-02 đã sử dụng thẻ truy cập dự phòng")
                .doesNotContain("CHAR-02 thừa nhận đã dùng thẻ phụ");

        mvc.perform(get("/api/detective/cases/" + caseId + "/chapters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chapters.length()").value(2));

        // 3. Cooperative Multiplayer Room (locked to v1Id)
        JsonNode room = json.readTree(mvc.perform(post("/api/detective/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "caseId", caseId,
                                "playerKey", "host-1",
                                "displayName", "Minh",
                                "roomName", "Nhóm Discord Tối Thứ 6"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lockedVersionId").value(v1Id))
                .andReturn().getResponse().getContentAsString());
        long roomId = room.get("roomId").asLong();
        String roomCode = room.get("roomCode").asText();
        long firstDocId = room.get("documents").get(0).get("id").asLong();

        mvc.perform(get("/api/detective/documents/" + firstDocId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.docCode").isNotEmpty());

        // Teammate joins room
        mvc.perform(post("/api/detective/rooms/" + roomCode + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "playerKey", "mate-2",
                                "displayName", "Lan"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.players.length()").value(2));

        // Host creates PRIVATE + SHARED highlights; teammate only sees SHARED
        mvc.perform(post("/api/detective/highlights")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "roomId", roomId,
                                "docCode", "DOC-03",
                                "quoteText", "Desktop-Scheduler-Task",
                                "noteText", "Secret solo hunch",
                                "visibility", "PRIVATE",
                                "playerKey", "host-1",
                                "displayName", "Minh"
                        ))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/detective/highlights")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "roomId", roomId,
                                "docCode", "DOC-03",
                                "quoteText", "IP nội bộ tầng 2",
                                "noteText", "Cả đội kiểm tra IP này",
                                "visibility", "SHARED",
                                "playerKey", "host-1",
                                "displayName", "Minh"
                        ))))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/detective/rooms/" + roomCode + "?playerKey=host-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.highlights.length()").value(2));

        mvc.perform(get("/api/detective/rooms/" + roomCode + "?playerKey=mate-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.highlights.length()").value(1))
                .andExpect(jsonPath("$.highlights[0].quoteText").value("IP nội bộ tầng 2"));

        // Team note + Team consensus decisions
        mvc.perform(post("/api/detective/team-notes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "roomId", roomId,
                                "title", "Phát hiện alibi giả",
                                "content", "Tin nhắn 21:20 gửi từ máy trạm tầng 2.",
                                "linkedDocCode", "DOC-03",
                                "playerKey", "mate-2",
                                "displayName", "Lan"
                        ))))
                .andExpect(status().isCreated());

        // Propose QST-01 & QST-02, then mate-2 agrees -> consensusReached=true
        for (var entry : Map.of("QST-01", "DOC-03", "QST-02", "CHAR-02").entrySet()) {
            mvc.perform(post("/api/detective/team-decisions")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "roomId", roomId,
                                    "chapterCode", "CH-01",
                                    "questionCode", entry.getKey(),
                                    "selectedAnswer", entry.getValue(),
                                    "playerKey", "host-1",
                                    "displayName", "Minh"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.consensusReached").value(false));

            mvc.perform(post("/api/detective/team-decisions")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "roomId", roomId,
                                    "chapterCode", "CH-01",
                                    "questionCode", entry.getKey(),
                                    "selectedAnswer", entry.getValue(),
                                    "playerKey", "mate-2",
                                    "displayName", "Lan"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.consensusReached").value(true));
        }

        // 4. Create & publish v1.1 -> active room remains locked to v1Id, and rollback to v1Id works
        JsonNode v11 = json.readTree(mvc.perform(post("/api/detective/admin/cases/" + caseId + "/versions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "majorUpdate", false,
                                "versionTag", "Patch",
                                "changeReason", "Sửa mô tả nhẹ"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        long v11Id = v11.get("id").asLong();
        assertThat(v11Id).isNotEqualTo(v1Id);

        mvc.perform(get("/api/detective/rooms/" + roomCode + "?playerKey=host-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lockedVersionId").value(v1Id));

        // Rollback test back to v1Id
        mvc.perform(post("/api/detective/admin/cases/" + caseId + "/rollback")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "targetVersionId", v1Id,
                                "reason", "Xác nhận ổn định bản v1.0"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedVersionId").value(v1Id));

        // 5. Submit Team Confrontation -> TRUE_SOLVE + Team Score 100
        mvc.perform(post("/api/detective/confrontations/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "roomId", roomId,
                                "accusedCharCode", "CHAR-02",
                                "supportingEvidenceCodes", List.of("DOC-03", "DOC-04"),
                                "reasoningSummary", "CHAR-02 dùng thẻ phụ tầng 2 và hẹn giờ tin nhắn 21:20.",
                                "playerKey", "host-1",
                                "displayName", "Minh"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcomeTier").value("TRUE_SOLVE"))
                .andExpect(jsonPath("$.teamScore").value(100))
                .andExpect(jsonPath("$.endingCode").value("END-01"))
                .andExpect(jsonPath("$.epilogue").isNotEmpty());

        // 6. Second room accusing wrong suspect -> WRONG_ACCUSED
        JsonNode room2 = json.readTree(mvc.perform(post("/api/detective/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "caseId", caseId,
                                "playerKey", "solo-2",
                                "displayName", "Huy"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        long room2Id = room2.get("roomId").asLong();

        mvc.perform(post("/api/detective/confrontations/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "roomId", room2Id,
                                "accusedCharCode", "CHAR-01",
                                "supportingEvidenceCodes", List.of("DOC-01"),
                                "reasoningSummary", "Tin vào lời khai nhìn thấy áo tối màu ở tầng 1.",
                                "playerKey", "solo-2",
                                "displayName", "Huy"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcomeTier").value("WRONG_ACCUSED"))
                .andExpect(jsonPath("$.endingCode").value("END-02"));
    }

    @Test
    void seededSerialAssassinationCaseIsPublishedAndPlayable() throws Exception {
        JsonNode published = json.readTree(mvc.perform(get("/api/detective/cases"))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString());
        JsonNode serial = null;
        for (JsonNode c : published) {
            if ("CKAT-SA-01".equals(c.get("caseCode").asText())) {
                serial = c;
                break;
            }
        }
        assertThat(serial).isNotNull();
        long saCaseId = serial.get("id").asLong();

        JsonNode detail = json.readTree(mvc.perform(get("/api/detective/cases/" + saCaseId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.characters.length()").value(5))
                        .andReturn().getResponse().getContentAsString());
        assertThat(detail.toString())
                .contains("/detective-cases/serial-01/char-01-victim.jpg")
                .doesNotContain("Hải Đăng tự ngắt cầu dao CAM-01 ngay cạnh phòng mình");

        JsonNode room = json.readTree(mvc.perform(post("/api/detective/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "caseId", saCaseId,
                                "playerKey", "sa-player",
                                "displayName", "Thám tử Khoa"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documents.length()").value(9))
                .andExpect(jsonPath("$.chaptersPackage.chapters.length()").value(3))
                .andReturn().getResponse().getContentAsString());
        assertThat(room.get("documents").toString())
                .contains("/detective-cases/serial-01/evd-scene.jpg")
                .contains("/detective-cases/serial-01/evd-cctv.jpg");
    }
}
