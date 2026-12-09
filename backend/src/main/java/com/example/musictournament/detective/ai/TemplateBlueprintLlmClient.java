package com.example.musictournament.detective.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class TemplateBlueprintLlmClient {

    private final ObjectMapper objectMapper;

    public TemplateBlueprintLlmClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String synthesizeStageJson(String stageName, String contextJson) {
        try {
            JsonNode ctx = contextJson != null && !contextJson.isBlank()
                    ? objectMapper.readTree(contextJson)
                    : objectMapper.createObjectNode();
            String title = ctx.path("title").asText("Hồ sơ Điều tra CkaT");
            String contentType = ctx.path("contentType").asText("ORIGINAL_MYSTERY");
            String difficulty = ctx.path("difficulty").asText("NORMAL");

            Object payload = switch (stageName) {
                case "RESEARCH_CONCEPT" -> buildResearchConcept(title, contentType);
                case "STORY_ARCHITECTURE" -> buildStoryArchitecture(title, difficulty);
                case "CHARACTER_CONSTRUCTION" -> buildCharacters(difficulty);
                case "MASTER_TIMELINE_CONSTRUCTION" -> buildTimeline();
                case "EVIDENCE_CONSTRUCTION" -> buildEvidence(difficulty);
                case "GAMEPLAY_CONSTRUCTION" -> buildGameplay(difficulty);
                case "ENDING_CONSTRUCTION" -> buildEndings();
                default -> throw new IllegalArgumentException("Stage AI không được hỗ trợ: " + stageName);
            };
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể tổng hợp blueprint cho stage " + stageName, ex);
        }
    }

    private Map<String, Object> buildResearchConcept(String title, String contentType) {
        return Map.of(
                "premise", "Khởi tạo khung điều tra tài liệu hợp tác cho vụ án: " + title,
                "setting", "Bối cảnh lưu trữ hồ sơ đa nguồn với lời khai, nhật ký ra vào và chứng từ giao dịch.",
                "recommendedContentType", contentType,
                "investigativeHooks", List.of(
                        "Đối chiếu thời điểm trên nhật ký thẻ từ với lời khai alibi",
                        "Kiểm tra chứng từ chuyển khoản phát sinh ngay trước thời điểm xảy ra sự việc"
                ),
                "historicalDisclaimer", "HISTORICAL_INSPIRATION".equals(contentType)
                        ? "Tài liệu tham khảo từ nguồn công khai, không biến suy đoán thành sự thật lịch sử."
                        : "Tác phẩm hư cấu nguyên bản do CkaT Detective Studio kiến tạo."
        );
    }

    private Map<String, Object> buildStoryArchitecture(String title, String difficulty) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("trueScenario", "Trong vụ án '" + title + "', CHAR-02 đã sử dụng thẻ truy cập dự phòng lúc 21:15 để đánh tráo hồ sơ và ngụy tạo alibi qua tin nhắn hẹn giờ.");
        map.put("culpritCharCode", "CHAR-02");
        map.put("accompliceCharCodes", "HARD".equals(difficulty) || "EXPERT".equals(difficulty) ? List.of("CHAR-03") : List.of());
        map.put("trueMotives", "Che giấu khoản thâm hụt tài chính trong báo cáo kiểm toán quý.");
        map.put("hiddenFacts", List.of(
                "Thẻ truy cập phụ được kích hoạt lại lúc 21:05",
                "Tin nhắn lúc 21:20 được gửi bằng tác vụ hẹn giờ trên máy trạm"
        ));
        map.put("hypotheses", List.of(
                Map.of("hypothesisCode", "HYP-01", "title", "CHAR-01 đột nhập trực tiếp qua cửa chính",
                        "description", "Giả thuyết ban đầu dựa trên lời khai nhân chứng nhìn thấy bóng người mặc áo khoác tối màu.",
                        "suspectCharCode", "CHAR-01", "competingHypothesis", true),
                Map.of("hypothesisCode", "HYP-02", "title", "CHAR-02 dùng thẻ phụ và tạo alibi giả bằng tin nhắn hẹn giờ",
                        "description", "Giả thuyết tổng hợp dữ liệu nhật ký hệ thống, lịch trình thẻ từ và chứng từ kiểm toán.",
                        "suspectCharCode", "CHAR-02", "competingHypothesis", true),
                Map.of("hypothesisCode", "HYP-03", "title", "Sự cố kỹ thuật ngẫu nhiên từ bảo trì điện",
                        "description", "Giả thuyết loại trừ lỗi hệ thống camera tự động.",
                        "suspectCharCode", "CHAR-03", "competingHypothesis", true)
        ));
        return map;
    }

    private Map<String, Object> buildCharacters(String difficulty) {
        List<Map<String, Object>> chars = new java.util.ArrayList<>(List.of(
                Map.of("charCode", "CHAR-01", "name", "Nguyễn Minh Quân", "roleType", "SUSPECT",
                        "occupation", "Trưởng ca vận hành", "publicBio", "Người phụ trách đóng cửa khu lưu trữ.",
                        "alibiSummary", "Khai đang kiểm tra kho tầng 1 từ 21:00 đến 21:30."),
                Map.of("charCode", "CHAR-02", "name", "Trần Hải Yến", "roleType", "SUSPECT",
                        "occupation", "Chuyên viên kiểm toán nội bộ", "publicBio", "Nắm quyền truy cập hồ sơ tài chính và danh sách thẻ từ.",
                        "alibiSummary", "Khai đang làm việc ở quán cà phê và gửi tin nhắn công việc lúc 21:20."),
                Map.of("charCode", "CHAR-03", "name", "Phạm Đức Thịnh", "roleType", "SUSPECT",
                        "occupation", "Kỹ thuật viên hệ thống", "publicBio", "Phụ trách bảo trì camera và hệ thống kiểm soát cửa.",
                        "alibiSummary", "Khai rời tòa nhà từ 20:45 và có hóa đơn gửi xe."),
                Map.of("charCode", "CHAR-04", "name", "Lê Thu Hà", "roleType", "WITNESS",
                        "occupation", "Nhân viên lễ tân trực tối", "publicBio", "Người ghi nhận người ra vào sảnh chính.",
                        "alibiSummary", "Trực tại quầy sảnh tầng trệt suốt ca tối.")
        ));
        if ("HARD".equals(difficulty) || "EXPERT".equals(difficulty)) {
            chars.add(Map.of("charCode", "CHAR-05", "name", "Vũ Hoàng Nam", "roleType", "SUSPECT",
                    "occupation", "Cố vấn đối ngoại", "publicBio", "Người có tranh chấp hợp đồng trước đó.",
                    "alibiSummary", "Tham dự cuộc gọi trực tuyến từ 20:50 đến 21:40."));
        }
        return Map.of(
                "characters", chars,
                "relationships", List.of(
                        Map.of("fromCharCode", "CHAR-01", "toCharCode", "CHAR-02", "relationType", "COWORKER",
                                "publicDescription", "Cộng tác trong đợt kiểm kê cuối quý."),
                        Map.of("fromCharCode", "CHAR-02", "toCharCode", "CHAR-03", "relationType", "FINANCIAL",
                                "publicDescription", "CHAR-02 phê duyệt phiếu thanh toán bảo trì của CHAR-03."),
                        Map.of("fromCharCode", "CHAR-04", "toCharCode", "CHAR-01", "relationType", "WITNESS_OF",
                                "publicDescription", "CHAR-04 xác nhận thấy CHAR-01 đi về hướng cầu thang lúc 21:05.")
                )
        );
    }

    private Map<String, Object> buildTimeline() {
        return Map.of(
                "publicEvents", List.of(
                        Map.of("eventCode", "EVT-01", "sequenceOrder", 1, "timeLabel", "20:45",
                                "title", "Kỹ thuật viên rời khu vực sảnh", "description", "CHAR-03 quẹt thẻ ra cổng bảo vệ.",
                                "involvedCharCodes", "CHAR-03", "disputed", false),
                        Map.of("eventCode", "EVT-02", "sequenceOrder", 2, "timeLabel", "21:05",
                                "title", "Thẻ dự phòng được kích hoạt", "description", "Log hệ thống ghi nhận lệnh kích hoạt thẻ phụ trong 20 phút.",
                                "involvedCharCodes", "CHAR-02,CHAR-03", "disputed", true),
                        Map.of("eventCode", "EVT-03", "sequenceOrder", 3, "timeLabel", "21:15",
                                "title", "Truy cập kho lưu trữ tài liệu", "description", "Cửa phòng lưu trữ mở bằng thẻ phụ trong 6 phút.",
                                "involvedCharCodes", "CHAR-01,CHAR-02", "disputed", true),
                        Map.of("eventCode", "EVT-04", "sequenceOrder", 4, "timeLabel", "21:20",
                                "title", "Tin nhắn xác nhận vị trí từ CHAR-02", "description", "Tin nhắn gửi trên nhóm nội bộ không kèm metadata định vị di động.",
                                "involvedCharCodes", "CHAR-02", "disputed", true)
                ),
                "sealedMasterTimeline", List.of(
                        Map.of("timeLabel", "21:05", "actualAction", "CHAR-02 dùng quyền kiểm toán kích hoạt thẻ phụ đã thu hồi", "actorCharCode", "CHAR-02"),
                        Map.of("timeLabel", "21:15", "actualAction", "CHAR-02 vào phòng lưu trữ đổi tập chứng từ gốc", "actorCharCode", "CHAR-02"),
                        Map.of("timeLabel", "21:20", "actualAction", "Tác vụ hẹn giờ trên máy trạm tự gửi tin nhắn tạo alibi cho CHAR-02", "actorCharCode", "CHAR-02")
                )
        );
    }

    private Map<String, Object> buildEvidence(String difficulty) {
        List<Map<String, Object>> docs = List.of(
                Map.of("docCode", "DOC-01", "docType", "WITNESS_STATEMENT", "title", "Lời khai lễ tân Lê Thu Hà",
                        "contentBody", "Khoảng 21:05 tôi thấy anh Quân đi qua sảnh tầng 1 mang theo chìa khóa kho kiểm kê.", "authorCharCode", "CHAR-04"),
                Map.of("docCode", "DOC-02", "docType", "CAMERA_LOG", "title", "Nhật ký kiểm soát thẻ từ & Camera hành lang",
                        "contentBody", "20:45 CHAR-03 quẹt thẻ ra ngoài. 21:15 thẻ phụ mã #BACKUP-09 mở cửa phòng lưu trữ tầng 2 khi camera hành lang đang chuyển chế độ backup.", "authorCharCode", "CHAR-03"),
                Map.of("docCode", "DOC-03", "docType", "MESSAGE_LOG", "title", "Header tin nhắn & Log máy trạm nội bộ",
                        "contentBody", "Tin nhắn gửi lúc 21:20 từ tài khoản CHAR-02 có User-Agent: Desktop-Scheduler-Task tại IP nội bộ tầng 2.", "authorCharCode", "CHAR-02"),
                Map.of("docCode", "DOC-04", "docType", "FINANCIAL_RECORD", "title", "Biên bản đối soát chứng từ kiểm toán",
                        "contentBody", "Phát hiện 3 chứng từ chi phí bị thay thế bản sao không dấu giáp lai thuộc phụ trách của CHAR-02.", "authorCharCode", "CHAR-02")
        );

        List<Map<String, Object>> evidences = List.of(
                Map.of("evidenceCode", "EVD-01", "docCode", "DOC-01", "title", "Nhân chứng thấy CHAR-01 gần kho tầng 1",
                        "purpose", "SUPPORT_HYPOTHESIS", "summary", "Gợi ý hướng nghi ngờ ban đầu vào CHAR-01 tại tầng 1.", "redHerring", true),
                Map.of("evidenceCode", "EVD-02", "docCode", "DOC-02", "title", "Thẻ phụ #BACKUP-09 mở phòng tầng 2 lúc 21:15",
                        "purpose", "ELIMINATE_SUSPECT", "summary", "Sự việc xảy ra ở tầng 2 bằng thẻ phụ, loại trừ giả thuyết đi cửa tầng 1.", "redHerring", false),
                Map.of("evidenceCode", "EVD-03", "docCode", "DOC-03", "title", "Header Desktop-Scheduler-Task tại IP tầng 2",
                        "purpose", "CREATE_CONTRADICTION", "summary", "Bác bỏ alibi ở quán cà phê của CHAR-02 lúc 21:20.", "redHerring", false),
                Map.of("evidenceCode", "EVD-04", "docCode", "DOC-04", "title", "Động cơ che giấu sai phạm chứng từ",
                        "purpose", "SUPPORT_HYPOTHESIS", "summary", "Xác nhận động cơ tài chính trực tiếp của CHAR-02.", "redHerring", false)
        );

        List<Map<String, Object>> relations = List.of(
                Map.of("sourceNodeType", "EVIDENCE", "sourceNodeCode", "EVD-01", "targetNodeType", "HYPOTHESIS", "targetNodeCode", "HYP-01",
                        "relationType", "SUPPORTS", "rationale", "Lời khai lễ tân tạm thời hỗ trợ hướng điều tra CHAR-01.", "proofDocCode", "DOC-01"),
                Map.of("sourceNodeType", "EVIDENCE", "sourceNodeCode", "EVD-02", "targetNodeType", "HYPOTHESIS", "targetNodeCode", "HYP-01",
                        "relationType", "REFUTES", "rationale", "Cửa mở bằng thẻ phụ ở tầng 2 lúc 21:15 bác bỏ hướng đột nhập tầng 1.", "proofDocCode", "DOC-02"),
                Map.of("sourceNodeType", "EVIDENCE", "sourceNodeCode", "EVD-03", "targetNodeType", "CHARACTER", "targetNodeCode", "CHAR-02",
                        "relationType", "CONTRADICTS", "rationale", "Tin nhắn 21:20 được gửi tự động từ IP nội bộ tầng 2.", "proofDocCode", "DOC-03"),
                Map.of("sourceNodeType", "EVIDENCE", "sourceNodeCode", "EVD-04", "targetNodeType", "HYPOTHESIS", "targetNodeCode", "HYP-02",
                        "relationType", "SUPPORTS", "rationale", "Chứng từ kiểm toán sai lệch chứng minh động cơ của CHAR-02.", "proofDocCode", "DOC-04"),
                Map.of("sourceNodeType", "EVIDENCE", "sourceNodeCode", "EVD-02", "targetNodeType", "HYPOTHESIS", "targetNodeCode", "HYP-03",
                        "relationType", "REFUTES", "rationale", "Lệnh kích hoạt thẻ phụ #BACKUP-09 lúc 21:05 bác bỏ giả thuyết sự cố kỹ thuật ngẫu nhiên.", "proofDocCode", "DOC-02")
        );

        Map<String, Object> sealedAnswers = Map.of(
                "QST-01", "DOC-03",
                "QST-02", "CHAR-02",
                "keyContradiction", "EVD-03 bác bỏ alibi lúc 21:20 của CHAR-02",
                "difficultyTarget", difficulty
        );

        return Map.of(
                "documents", docs,
                "evidence", evidences,
                "relations", relations,
                "sealedEvidenceAnswers", sealedAnswers
        );
    }

    private Map<String, Object> buildGameplay(String difficulty) {
        boolean multiChapter = !"EASY".equals(difficulty);
        List<Map<String, Object>> chapters = multiChapter
                ? List.of(
                Map.of("chapterCode", "CH-01", "chapterOrder", 1, "title", "Chặng 1: Hiện trường & Lời khai ban đầu",
                        "briefing", "Phân tích lời khai nhân chứng và nhật ký thẻ từ để xác định ai thực sự tiếp cận tầng 2.",
                        "docCodes", List.of("DOC-01", "DOC-02")),
                Map.of("chapterCode", "CH-02", "chapterOrder", 2, "title", "Chặng 2: Dấu vết số & Động cơ tài chính",
                        "briefing", "Đối chiếu metadata tin nhắn và biên bản kiểm toán để vạch trần alibi giả.",
                        "docCodes", List.of("DOC-03", "DOC-04")))
                : List.of(
                Map.of("chapterCode", "CH-01", "chapterOrder", 1, "title", "Chặng 1: Toàn bộ hồ sơ điều tra",
                        "briefing", "Tổng hợp toàn bộ tài liệu để xác định người sử dụng thẻ phụ và lý do.",
                        "docCodes", List.of("DOC-01", "DOC-02", "DOC-03", "DOC-04")));

        String q2Chapter = multiChapter ? "CH-02" : "CH-01";
        return Map.of(
                "chapters", chapters,
                "questions", List.of(
                        Map.of("chapterCode", "CH-01", "questionCode", "QST-01",
                                "prompt", "Tài liệu nào chứng minh alibi 21:20 của nghi phạm không đáng tin cậy?",
                                "questionType", "SHORT_TEXT", "options", List.of("DOC-01", "DOC-02", "DOC-03", "DOC-04"), "maxPoints", 20),
                        Map.of("chapterCode", q2Chapter, "questionCode", "QST-02",
                                "prompt", "Ai là chủ mưu thực sự đã đánh tráo chứng từ tại phòng lưu trữ?",
                                "questionType", "SUSPECT_ACCUSATION", "options", List.of("CHAR-01", "CHAR-02", "CHAR-03"), "maxPoints", 30)
                ),
                "challenges", List.of(
                        Map.of("chapterCode", "CH-01", "challengeCode", "CHL-01",
                                "title", "Bác bỏ giả thuyết mồi (HYP-01)", "challengeType", "CONTRADICTION_HUNT"),
                        Map.of("chapterCode", q2Chapter, "challengeCode", "CHL-02",
                                "title", "Đối chất kết luận chủ mưu", "challengeType", "CONFRONTATION")
                )
        );
    }

    private Map<String, Object> buildEndings() {
        return Map.of(
                "endings", List.of(
                        Map.of("endingCode", "END-01", "title", "Chân tướng phơi bày", "endingTier", "TRUE_SOLVE",
                                "publicSummary", "Đội điều tra chỉ ra chính xác thủ phạm, chứng minh được alibi giả và động cơ kiểm toán.",
                                "conditionType", "CONFRONTATION_MATCH", "publicRuleDescription", "Xác định đúng chủ mưu và cung cấp bằng chứng bác bỏ alibi.",
                                "sealedRuleAndEpilogue", Map.of("requiredAccused", "CHAR-02", "requiredEvidence", "EVD-03",
                                        "epilogue", "CHAR-02 thừa nhận đã dùng thẻ phụ và hẹn giờ tin nhắn trên máy trạm tầng 2.")),
                        Map.of("endingCode", "END-02", "title", "Buộc tội nhầm người", "endingTier", "WRONG_ACCUSED",
                                "publicSummary", "Đội điều tra kết luận theo hướng mồi mà chưa kiểm chứng metadata thẻ từ và tin nhắn.",
                                "conditionType", "CONFRONTATION_MISMATCH", "publicRuleDescription", "Kết tội sai nghi phạm hoặc thiếu chứng cứ phản biện.",
                                "sealedRuleAndEpilogue", Map.of("requiredAccused", "OTHER",
                                        "epilogue", "CHAR-01 được minh oan sau khi kiểm tra lại log thẻ phụ tầng 2."))
                )
        );
    }
}
