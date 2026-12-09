package com.example.musictournament.detective.common;

import com.example.musictournament.detective.cases.*;
import com.example.musictournament.detective.cases.CaseDtos.CreateCaseRequest;
import com.example.musictournament.detective.character.CaseCharacter.CharacterRoleType;
import com.example.musictournament.detective.character.CharacterService;
import com.example.musictournament.detective.character.CharacterService.CharacterUpsertRequest;
import com.example.musictournament.detective.character.CharacterService.RelationshipCreateRequest;
import com.example.musictournament.detective.evidence.CaseDocument.DocumentType;
import com.example.musictournament.detective.evidence.CaseEvidence.EvidencePurpose;
import com.example.musictournament.detective.evidence.EvidenceRelation.GraphNodeType;
import com.example.musictournament.detective.evidence.EvidenceRelation.GraphRelationType;
import com.example.musictournament.detective.evidence.EvidenceService;
import com.example.musictournament.detective.evidence.EvidenceService.DocumentUpsertRequest;
import com.example.musictournament.detective.evidence.EvidenceService.EvidenceUpsertRequest;
import com.example.musictournament.detective.evidence.EvidenceService.RelationCreateRequest;
import com.example.musictournament.detective.gameplay.CaseChallenge.ChallengeType;
import com.example.musictournament.detective.gameplay.CaseEnding.EndingTier;
import com.example.musictournament.detective.gameplay.CaseQuestion.QuestionType;
import com.example.musictournament.detective.gameplay.GameplayService;
import com.example.musictournament.detective.gameplay.GameplayService.*;
import com.example.musictournament.detective.release.ReleaseManagerService;
import com.example.musictournament.detective.release.ReviewQueueService;
import com.example.musictournament.detective.sealed.SealedVaultService;
import com.example.musictournament.detective.simulation.PlaytestSimulationService;
import com.example.musictournament.detective.story.StoryService;
import com.example.musictournament.detective.story.StoryService.HypothesisUpsertRequest;
import com.example.musictournament.detective.timeline.TimelineService;
import com.example.musictournament.detective.timeline.TimelineService.TimelineUpsertRequest;
import com.example.musictournament.detective.validation.ValidationOrchestratorService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@Order(3)
public class SerialAssassinationCaseSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SerialAssassinationCaseSeeder.class);
    public static final String SEED_CASE_CODE = "CKAT-SA-01";

    private final DetectiveProperties properties;
    private final DetectiveCaseRepository caseRepo;
    private final CaseService caseService;
    private final CharacterService characterService;
    private final TimelineService timelineService;
    private final StoryService storyService;
    private final EvidenceService evidenceService;
    private final GameplayService gameplayService;
    private final SealedVaultService sealedVaultService;
    private final PlaytestSimulationService playtestService;
    private final ValidationOrchestratorService validationService;
    private final ReviewQueueService reviewQueueService;
    private final ReleaseManagerService releaseService;
    private final ObjectMapper objectMapper;

    public SerialAssassinationCaseSeeder(
            DetectiveProperties properties,
            DetectiveCaseRepository caseRepo,
            CaseService caseService,
            CharacterService characterService,
            TimelineService timelineService,
            StoryService storyService,
            EvidenceService evidenceService,
            GameplayService gameplayService,
            SealedVaultService sealedVaultService,
            PlaytestSimulationService playtestService,
            ValidationOrchestratorService validationService,
            ReviewQueueService reviewQueueService,
            ReleaseManagerService releaseService,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.caseRepo = caseRepo;
        this.caseService = caseService;
        this.characterService = characterService;
        this.timelineService = timelineService;
        this.storyService = storyService;
        this.evidenceService = evidenceService;
        this.gameplayService = gameplayService;
        this.sealedVaultService = sealedVaultService;
        this.playtestService = playtestService;
        this.validationService = validationService;
        this.reviewQueueService = reviewQueueService;
        this.releaseService = releaseService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(String... args) {
        if (!properties.getSeed().isEnabled()) {
            return;
        }
        if (caseRepo.findByCaseCodeIgnoreCase(SEED_CASE_CODE).isPresent()) {
            return;
        }

        try {
            authenticateAs("studio-admin", DetectiveRole.ADMIN);

            var detail = caseService.createCase(new CreateCaseRequest(
                    SEED_CASE_CODE,
                    "Bản Án Ba Đêm Mưa",
                    "Trong vòng 6 ngày tại Khu tập thể Thanh Hà, ba thành viên thuộc Hội đồng thẩm định quỹ bảo tồn năm 2018 lần lượt tử vong ngay trong phòng đọc khóa kín vào những đêm mưa. Không có dấu cạy cửa, không vết thương ngoài, nhưng tại hiện trường thứ ba cảnh sát thu được chiếc máy đếm nhịp bằng đồng kẹt ở đúng phút 22:35.",
                    ContentType.ORIGINAL_MYSTERY,
                    CaseDifficulty.HARD,
                    3,
                    4,
                    3,
                    List.of()
            ));
            Long caseId = detail.summary().id();
            Long verId = detail.summary().currentVersionId();

            // 1. Characters with real portrait URLs
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-01", "Lê Minh Quân", CharacterRoleType.VICTIM,
                    "Nhạc trưởng / Cựu Trưởng ban Văn hóa khu Thanh Hà",
                    "Nạn nhân thứ ba, 54 tuổi. Từng giữ vai trò chủ chốt trong Hội đồng thẩm định quỹ bảo tồn khu tập thể năm 2018.",
                    "Tử vong tại phòng đọc tầng 2 khoảng 22:30–22:45 ngày 08/04/2025.",
                    "/detective-cases/serial-01/char-01-victim.jpg"
            ));
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-02", "Nguyễn Hải Đăng", CharacterRoleType.SUSPECT,
                    "Trưởng phòng lưu trữ tư liệu khu Thanh Hà",
                    "38 tuổi, tác phong điềm đạm, am hiểu toàn bộ sơ đồ điện - tủ hồ sơ cũ và sở hữu bản lưu sự cố cháy kho năm 2018.",
                    "Khai ngồi khóa trái trong phòng lưu trữ suốt từ 21:00 đến 23:30 đọc tài liệu, không ra ngoài trời mưa.",
                    "/detective-cases/serial-01/char-02-suspect.jpg"
            ));
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-03", "Trần Ngọc Lan", CharacterRoleType.SUSPECT,
                    "Điều dưỡng viên Phòng khám Đa khoa Thanh Hà",
                    "34 tuổi, phụ trách trực tủ thuốc bảng A và thường xuyên giao lưu thuốc bổ cho các hộ cao tuổi trong khu.",
                    "Khai trực tại phòng khám đến 21:45 rồi về thẳng căn hộ tầng 1 ngủ, không mang đồ ra khỏi phòng khám.",
                    "/detective-cases/serial-01/char-03-suspect.jpg"
            ));
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-04", "Phạm Quốc Bảo", CharacterRoleType.SUSPECT,
                    "Cựu Tổ trưởng Bảo vệ Khu tập thể",
                    "46 tuổi, nắm chìa khóa cổng sau và van nước tầng thượng. Từng bị ông Quân kỷ luật cắt phụ cấp năm 2021.",
                    "Camera ghi lại cảnh đi lên cầu thang lúc 22:14 nhưng khai chỉ lên khóa van nước bị rò.",
                    "/detective-cases/serial-01/char-04-suspect.jpg"
            ));
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-05", "Vũ Hoàng Nam", CharacterRoleType.WITNESS,
                    "Nhân viên giao hàng & Kỹ thuật âm thanh",
                    "28 tuổi, nhận đơn giao gói trà thảo mộc lúc 19:30 tối xảy ra vụ án thứ ba.",
                    "Có hóa đơn đăng nhập máy tính tại quán Internet đầu ngõ từ 21:40 đến 23:10.",
                    "/detective-cases/serial-01/char-05-suspect.jpg"
            ));

            characterService.createRelationship(caseId, verId, new RelationshipCreateRequest(
                    "CHAR-02", "CHAR-03", "ACQUAINTANCE",
                    "Hải Đăng và Ngọc Lan cùng tham gia nhóm thiện nguyện khu tập thể và thường trao đổi hồ sơ y tế người cao tuổi."));
            characterService.createRelationship(caseId, verId, new RelationshipCreateRequest(
                    "CHAR-04", "CHAR-01", "CONFLICT",
                    "Ông Quân từng ký quyết định cắt phụ cấp bảo vệ của ông Bảo sau mâu thuẫn nội bộ."));
            characterService.createRelationship(caseId, verId, new RelationshipCreateRequest(
                    "CHAR-05", "CHAR-03", "HANDOFF",
                    "Vũ Hoàng Nam khai đã giao gói trà thuốc của ông Quân trực tiếp cho cô Lan tại quầy lễ tân phòng khám."));

            // 2. Public Timeline
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-01", 1, "19:30 · 08/04", null, "Giao nhận gói trà thảo mộc",
                    "Vũ Hoàng Nam mang đơn trà thảo mộc tới khu tập thể nhưng giao tại sảnh phòng khám cho Trần Ngọc Lan.",
                    "Sảnh tầng 1", "CHAR-05,CHAR-03", false));
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-02", 2, "22:14 · 08/04", null, "Bóng người mặc áo mưa tại cầu thang",
                    "Camera 02 ghi nhận Phạm Quốc Bảo đi lên tầng thượng kiểm tra van nước khi trời mưa to.",
                    "Cầu thang khu A", "CHAR-04", true));
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-03", 3, "22:22 · 08/04", null, "Người mang ô đen rời cửa hông",
                    "Camera 04 ghi nhận một người dáng cao gầy mang ô đen đi vòng từ khu vườn kho cũ tiến về dãy B.",
                    "Cổng hông khu tập thể", "CHAR-02", true));
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-04", 4, "22:35 · 08/04", null, "Thời điểm tử vong nạn nhân thứ 3",
                    "Máy đếm nhịp bằng đồng trên bàn đọc bị va đổ và dừng đúng nhịp lúc tách trà vỡ.",
                    "Phòng đọc nhà ông Quân", "CHAR-01", false));
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-05", 5, "22:41 · 08/04", null, "Camera hành lang tầng 2 mất tín hiệu 90 giây",
                    "Bộ ngắt mạch phụ của hành lang tầng 2 sụt áp đột ngột trong 90 giây rồi tự khôi phục.",
                    "Hành lang tầng 2", "CHAR-02", true));

            // 3. Hypotheses
            storyService.createHypothesis(caseId, verId, new HypothesisUpsertRequest(
                    "HYP-01", "Ông Phạm Quốc Bảo trả thù cá nhân bằng cách đột nhập lúc 22:14",
                    "Giả thuyết ban đầu dựa vào camera cầu thang và mâu thuẫn cắt phụ cấp năm 2021.", "CHAR-04", true));
            storyService.createHypothesis(caseId, verId, new HypothesisUpsertRequest(
                    "HYP-02", "Đường dây trả thù hồ sơ 2018 do Nguyễn Hải Đăng chủ mưu cùng Trần Ngọc Lan",
                    "Hải Đăng lợi dụng sơ đồ điện và ô che mặt lúc mất tín hiệu camera; Ngọc Lan cung cấp liều Aconitine pha sẵn trong trà cho cả 3 nạn nhân.",
                    "CHAR-02", true));
            storyService.createHypothesis(caseId, verId, new HypothesisUpsertRequest(
                    "HYP-03", "Nhân viên giao hàng Vũ Hoàng Nam tự tráo độc vào đơn trà",
                    "Giả thuyết kiểm chứng xem shipper có tiếp cận trực tiếp nguồn độc dược hay bị gài bẫy.", "CHAR-05", true));

            // 4. Official Formatted Vietnamese Documents (9 docs across 3 chapters)
            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-01", DocumentType.FORENSIC_REPORT, "Biên bản khám nghiệm hiện trường vụ thứ 3",
                    """
                    CƠ QUAN: CÔNG AN KHU VỰC THANH HÀ
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0408-THH
                    NGÀY LẬP: Thanh Hà, ngày 09 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN KHÁM NGHIỆM HIỆN TRƯỜNG
                    PHỤ ĐỀ: (Vụ án mạng thứ 3 trong chuỗi 3 đêm mưa — Nạn nhân Lê Minh Quân)
                    NGƯỜI KHAI: Ông Phạm Quốc Bảo (Bảo vệ trực chứng kiến mở cửa)
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hồi 06 giờ 45 phút ngày 09/04/2025, tại phòng đọc căn hộ B204 nhà ông Lê Minh Quân (sinh năm 1971), Đội Điều tra tổng hợp phối hợp giám định viên pháp y đã tiến hành khám nghiệm hiện trường theo trình tự tố tụng.
                    I. NGƯỜI TIẾN HÀNH VÀ THÀNH PHẦN THAM GIA
                    Thượng úy Trần Minh Khoa — Điều tra viên thụ lý chính; Bác sĩ Đỗ Thị Quyên — Giám định viên pháp y; Ông Phạm Quốc Bảo — Bảo vệ khu tập thể.
                    II. NỘI DUNG KHÁM NGHIỆM HIỆN TRƯỜNG
                    1. Tình trạng thi thể. Nạn nhân gục bên bàn đọc gỗ, mặc áo sơ mi xám. Không có vết thương hở do hung khí cơ học, không có dấu hiệu vật lộn hay xáo trộn đồ đạc giá trị.
                    2. Tình trạng căn phòng. Cửa chính không có dấu cạy phá, tuy nhiên nền gạch trước cửa bàn làm việc in rõ vết bùn đất sét đỏ theo dấu đế giày thể thao rãnh ziczac cỡ 40. Mép cửa gỗ dựng một chiếc ô đen còn ẩm nước.
                    3. Vật chứng thu giữ.
                    | Mã | Mô tả vật chứng | Vị trí phát hiện |
                    | V1 | Tách trà gốm trắng vỡ đôi, còn đọng cặn trà nâu sẫm có mùi hắc nhẹ | Mặt bàn đọc bằng gỗ |
                    | V2 | Máy đếm nhịp bằng đồng cổ bị gạt lệch cần gõ, kim kẹt chỉ 22:35 | Sát cạnh tách trà V1 |
                    | V3 | Chiếc ô gấp màu đen đầu mũi bám bùn đất sét đỏ | Dựng sát cánh cửa gỗ phòng đọc |
                    | V4 | Hộp thuốc trợ tim hàng ngày của nạn nhân, vẫn đủ liều tối 08/04 | Ngăn kéo trên bên phải |
                    | V5 | Phiếu giao nhận trà thảo mộc ghi tay không có tên người đặt | Bên cạnh tập bản nhạc trên bàn |
                    """,
                    "CHAR-01", null, "/detective-cases/serial-01/evd-scene.jpg", true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-02", DocumentType.AUTOPSY_REPORT, "Báo cáo pháp y liên hoàn 3 nạn nhân",
                    """
                    CƠ QUAN: PHÒNG KỸ THUẬT HÌNH SỰ
                    ĐƠN VỊ: PHÂN VIỆN PHÁP Y ĐỘC CHẤT
                    SỐ: 25/PY-0904
                    NGÀY LẬP: Thanh Hà, ngày 09 tháng 4 năm 2025
                    TIÊU ĐỀ: BÁO CÁO GIÁM ĐỊNH PHÁP Y & ĐỐI CHIẾU LIÊN HOÀN
                    PHỤ ĐỀ: (Tổng hợp kết quả độc chất học đối với 03 nạn nhân Đỗ Thành Công, Nguyễn Kim Oanh và Lê Minh Quân)
                    NGƯỜI KHAI: Bác sĩ Đỗ Thị Quyên
                    NGƯỜI LẬP: Trung tá Nguyễn Văn Minh
                    I. ĐỐI CHIẾU CHUỖI TỬ VONG TRONG 6 NGÀY
                    | Nạn nhân | Thời điểm tử vong dự kiến | Chẩn đoán ban đầu | Kết quả sắc ký độc chất |
                    | Đỗ Thành Công (61t) | 22:30–22:45 đêm mưa 02/04 | Suy tim cấp | Dương tính Aconitine nồng độ 3.1 mg/kg |
                    | Nguyễn Kim Oanh (58t) | 22:30–22:45 đêm mưa 05/04 | Đột quỵ khi ngủ | Dương tính Aconitine nồng độ 3.2 mg/kg |
                    | Lê Minh Quân (54t) | 22:35 đêm mưa 08/04 | Ngừng tim đột ngột | Dương tính Aconitine nồng độ 3.2 mg/kg trong cặn trà V1 |
                    II. KẾT LUẬN CHUYÊN MÔN
                    1. Phương thức gây án đồng nhất. Cả ba nạn nhân đều bị đầu độc bằng hoạt chất Aconitine tinh chế (chiết xuất từ củ Ô đầu) hòa tan trong nước nóng lúc muộn.
                    2. Yêu cầu kỹ thuật pha chế. Aconitine ở dạng thô rất đắng và gây tê lưỡi ngay lập tức. Để đạt liều gây ngừng tim sau 10–15 phút mà nạn nhân vẫn uống hết tách trà đòi hỏi người pha chế phải nắm vững quy trình tách chiết dược lý bảng A tại cơ sở y tế.
                    3. Mối liên hệ nhân thân. Tra cứu hồ sơ lưu trú cho thấy cả 3 nạn nhân đều từng ngồi chung Hội đồng thẩm định quỹ bảo tồn khu Thanh Hà năm 2018.
                    """,
                    null, null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-03", DocumentType.WITNESS_STATEMENT, "Biên bản lời khai shipper Vũ Hoàng Nam",
                    """
                    CƠ QUAN: CÔNG AN KHU VỰC THANH HÀ
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0409-LK1
                    NGÀY LẬP: Thanh Hà, ngày 09 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GHI LỜI KHAI
                    PHỤ ĐỀ: (Hồ sơ số CKAT-SA-01)
                    NGƯỜI KHAI: Vũ Hoàng Nam
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hôm nay, hồi 09:15 ngày 09 tháng 4 năm 2025, tại trụ sở Đội Điều tra tổng hợp, tiến hành ghi lời khai của anh Vũ Hoàng Nam, 28 tuổi, nhân viên giao hàng tự do.
                    Hỏi: Tối ngày 08/04/2025 anh có mang gói trà thảo mộc đến khu tập thể Thanh Hà lúc mấy giờ?
                    Đáp: Khoảng 19 giờ 30 phút. Trên đơn app ghi người đặt là tài khoản ẩn danh, yêu cầu giao tới tầng 2 nhà ông Quân nhưng thanh toán trước rồi.
                    Hỏi: Anh có trực tiếp đưa gói trà cho ông Lê Minh Quân không?
                    Đáp: Không ạ. Khi tôi vừa vào sảnh tầng 1 thì chị Trần Ngọc Lan — điều dưỡng phòng khám — bước ra nói ông Quân đang nghỉ mệt nên bảo tôi đưa chị ấy cầm hộ lên sau, vì đằng nào lát chị Lan cũng mang đơn thuốc cho mấy cụ tầng 2.
                    Hỏi: Sau khi bàn giao gói trà anh đi đâu từ 21:30 đến 23:10?
                    Đáp: Trời đổ mưa to nên tôi tạt vào quán Cyber Net số 18 đầu ngõ ngồi chơi game cùng bạn. Quán có xuất hóa đơn điện tử đăng nhập tài khoản từ 21:40 đến 23:10, chủ quán xác nhận được.
                    """,
                    "CHAR-05", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-04", DocumentType.CAMERA_LOG, "Biên bản trích xuất 4 mắt camera khu tập thể",
                    """
                    CƠ QUAN: CÔNG AN KHU VỰC THANH HÀ
                    ĐƠN VỊ: TỔ KỸ THUẬT PHÒNG CHỐNG TỘI PHẠM
                    SỐ: 25/0409-CAM
                    NGÀY LẬP: Thanh Hà, ngày 09 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN TRÍCH XUẤT HỆ THỐNG CAMERA AN NINH
                    PHỤ ĐỀ: (Ghi nhận từ 22:00 đến 23:00 đêm 08/04/2025 tại 4 góc quay khu Thanh Hà)
                    NGƯỜI KHAI: Tổ trưởng kỹ thuật Lê Văn Hậu
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    I. DIỄN BIẾN GHI NHẬN TRÊN BỐN KHUNG HÌNH GIÁM SÁT
                    | Khung giờ | Kênh Camera | Nội dung quan sát được |
                    | 22:14:08 | CAM-02 Cầu thang | Ông Phạm Quốc Bảo mặc áo mưa xanh cầm đèn pin đi lên hướng tầng thượng |
                    | 22:22:31 | CAM-04 Cổng hông | Một bóng người cao gầy đeo kính, che kín mặt bằng chiếc ô đen đi từ lối vườn kho lưu trữ cũ tiến về dãy B |
                    | 22:41:00 | CAM-01 Hành lang B2 | Tín hiệu hành lang trước căn hộ ông Quân đột ngột ngắt đen hoàn toàn trong 90 giây |
                    | 22:42:30 | CAM-01 Hành lang B2 | Tín hiệu khôi phục, hành lang hoàn toàn trống, cửa B204 khép kín |
                    II. GHI CHÚ KỸ THUẬT
                    Bộ cầu dao ngắt riêng nhánh CAM-01 không nằm ở trạm bảo vệ ngoài cổng mà được đấu nối chung trong hộp kỹ thuật bên hành lang Phòng lưu trữ tư liệu nơi anh Nguyễn Hải Đăng làm việc.
                    """,
                    null, null, "/detective-cases/serial-01/evd-cctv.jpg", true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-05", DocumentType.SUSPECT_STATEMENT, "Biên bản ghi lời khai ông Phạm Quốc Bảo",
                    """
                    CƠ QUAN: CÔNG AN KHU VỰC THANH HÀ
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0409-LK2
                    NGÀY LẬP: Thanh Hà, ngày 09 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GHI LỜI KHAI
                    PHỤ ĐỀ: (Hồ sơ số CKAT-SA-01)
                    NGƯỜI KHAI: Phạm Quốc Bảo
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hỏi: Tối 08/04 camera quay được ông lên cầu thang lúc 22:14. Ông đi đâu?
                    Đáp: Tối nào mưa lớn bồn nước tầng 3 cũng tràn. Tôi mặc áo mưa xanh đi thẳng lên khóa van phao rồi xuống trạm gác trước 22:25. Tôi không hề ghé tầng 2.
                    Hỏi: Nhưng giữa ông và ông Quân từng có mâu thuẫn cắt phụ cấp bảo vệ?
                    Đáp: Chuyện từ năm 2021 tôi bực thật, nhưng ông Công và bà Oanh ở 2 vụ trước có làm gì tôi đâu mà tôi hại họ?
                    Hỏi: Đôi giày ông đi tối qua cỡ bao nhiêu và loại đế gì?
                    Đáp: Tôi mang ủng cao su bảo hộ cỡ 43 đế trơn hoàn toàn, hiện vẫn để ngoài hiên trạm gác cho cán bộ kiểm tra. Dấu giày cỡ 40 rãnh ziczac trong phòng đọc chắc chắn không phải của tôi.
                    """,
                    "CHAR-04", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-06", DocumentType.SUSPECT_STATEMENT, "Biên bản ghi lời khai điều dưỡng Trần Ngọc Lan",
                    """
                    CƠ QUAN: CÔNG AN KHU VỰC THANH HÀ
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0409-LK3
                    NGÀY LẬP: Thanh Hà, ngày 09 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GHI LỜI KHAI
                    PHỤ ĐỀ: (Hồ sơ số CKAT-SA-01)
                    NGƯỜI KHAI: Trần Ngọc Lan
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hỏi: Anh Nam giao hàng khai đã đưa gói trà của ông Quân cho chị lúc 19:30 tối 08/04. Chị đặt nó ở đâu?
                    Đáp: Tôi cầm lên gác đặt ở kẹp cửa căn hộ ông Quân lúc gần 20 giờ rồi về phòng ngủ, không pha hay mở gói trà.
                    Hỏi: Phòng khám chị phụ trách có bảo quản chế phẩm dược liệu Ô đầu chứa Aconitine không?
                    Đáp: Có trong tủ thuốc bảng A phục vụ châm cứu giảm đau. Nhưng... chìa khóa phụ của tủ bị thất lạc từ cuối tháng 3 rồi, tôi chưa kịp báo cáo.
                    Hỏi: Năm 2018 em trai chị từng có đơn kiến nghị Hội đồng thẩm định quỹ bảo tồn Thanh Hà đúng không?
                    Đáp: Việc gia đình cũ lâu rồi, em tôi bị gạch tên khỏi danh sách hỗ trợ sau vụ cháy kho nên chuyển đi nơi khác. Chuyện đó chẳng liên quan gì đến công việc hiện tại của tôi.
                    """,
                    "CHAR-03", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-07", DocumentType.SUSPECT_STATEMENT, "Biên bản ghi lời khai Nguyễn Hải Đăng",
                    """
                    CƠ QUAN: CÔNG AN KHU VỰC THANH HÀ
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0409-LK4
                    NGÀY LẬP: Thanh Hà, ngày 09 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GHI LỜI KHAI
                    PHỤ ĐỀ: (Hồ sơ số CKAT-SA-01)
                    NGƯỜI KHAI: Nguyễn Hải Đăng
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hỏi: Tối ngày 08/04/2025 anh có mặt ở đâu từ 21:00 đến 23:30?
                    Đáp: Tôi ngồi một mình trong Phòng lưu trữ tư liệu ở dãy nhà sau để số hóa tài liệu cũ. Trời mưa to nên tôi khóa cửa trong suốt buổi tối, không bước chân ra ngoài.
                    Hỏi: Camera hành lang tầng 2 ngắt điện lúc 22:41 tại hộp cầu dao ngay cạnh phòng anh. Anh có nghe hay thấy ai lại gần đó không?
                    Đáp: Phòng tôi cách âm, tôi đeo tai nghe nghe nhạc cổ điển nên không biết gì. Chắc do sét đánh chập mạch trời mưa thôi.
                    Hỏi: Anh có sở hữu ô gấp màu đen hay đi giày thể thao cỡ 40 không?
                    Đáp: Không, tôi luôn dùng áo mưa bộ để xe máy và chỉ đi giày tây cỡ 41.
                    """,
                    "CHAR-02", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-08", DocumentType.FINANCIAL_RECORD, "Kiểm kê tủ dược bảng A & Giám định dấu bùn",
                    """
                    CƠ QUAN: CÔNG AN KHU VỰC THANH HÀ
                    ĐƠN VỊ: TỔ HẬU CẦN & GIÁM ĐỊNH KỸ THUẬT
                    SỐ: 25/0410-GD
                    NGÀY LẬP: Thanh Hà, ngày 10 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN ĐỐI CHIẾU KHO DƯỢC & GIÁM ĐỊNH ĐỊA CHẤT VẬT CHỨNG
                    PHỤ ĐỀ: (Phân tích mẫu đất sét đỏ V3 và nhật ký xuất nhập tủ độc bảng A)
                    NGƯỜI KHAI: Dược sĩ trưởng Lê Hồng Nhung
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    I. ĐỐI CHIẾU TỦ DƯỢC BẢNG A PHÒNG KHÁM THANH HÀ
                    | Thời điểm kiểm tra | Chênh lệch tồn kho | Ca trực phụ trách |
                    | Đêm 01/04/2025 | Thiếu 01 ống chiết xuất Aconitine 5mg | Trần Ngọc Lan (CHAR-03) |
                    | Đêm 04/04/2025 | Thiếu 01 ống chiết xuất Aconitine 5mg | Trần Ngọc Lan (CHAR-03) |
                    | Đêm 07/04/2025 | Thiếu 01 ống chiết xuất Aconitine 5mg | Trần Ngọc Lan (CHAR-03) |
                    Ổ khóa tủ không có vết trầy xước hay mở bằng dị vật; 3 ống thuốc biến mất trùng khớp trước đúng 1 ngày mỗi vụ án mạng.
                    II. GIÁM ĐỊNH ĐẤT SÉT ĐỎ TRÊN CHIẾC Ô ĐEN (V3) & DẤU GIÀY CỠ 40
                    1. Mẫu bùn đất sét đỏ dính trên mũi ô đen V3 và đế giày rãnh ziczac cỡ 40 chỉ tồn tại ở khoảnh vườn sau Phòng lưu trữ tư liệu cũ (nơi Hải Đăng giữ chìa khóa riêng).
                    2. Kiểm tra tủ cá nhân tại phòng lưu trữ phát hiện hộp giày thể thao cỡ 40 mới mua đứng tên Nguyễn Hải Đăng, bên trong đôi giày đã biến mất sau tối 08/04.
                    """,
                    null, null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-09", DocumentType.MESSAGE_LOG, "Trích xuất tin nhắn ẩn & Hồ sơ mật năm 2018",
                    """
                    CƠ QUAN: PHÒNG AN NINH MẠNG & LƯU TRỮ
                    ĐƠN VỊ: TỔ TRÍCH XUẤT CHỨNG CỨ SỐ
                    SỐ: 25/0410-SO
                    NGÀY LẬP: Thanh Hà, ngày 10 tháng 4 năm 2025
                    TIÊU ĐỀ: TRÍCH XUẤT TIN NHẮN MÃ HÓA & HỒ SƠ QUỸ BẢO TỒN 2018
                    PHỤ ĐỀ: (Phục hồi dữ liệu trên máy trạm phòng lưu trữ và SIM rác thu hồi)
                    NGƯỜI KHAI: Kỹ sư an ninh mạng Hoàng Tuấn Anh
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    I. HỒ SƠ MẬT CHÁY KHO THANH HÀ NĂM 2018
                    Bản gốc giấu trong két phòng lưu trữ ghi nhận vụ hỏa hoạn năm 2018 do cắt xén hệ thống dây dẫn đã khiến 2 vợ chồng thủ kho (cha mẹ đẻ của Nguyễn Hải Đăng) tử vong và em trai Trần Ngọc Lan bị thương nặng nhưng bị Hội đồng 3 người gồm Đỗ Thành Công, Nguyễn Kim Oanh và Lê Minh Quân ký biên bản khép lại thành "lỗi sinh hoạt" để tránh bồi thường.
                    II. NHẬT KÝ TIN NHẮN PHỤC HỒI GIỮA "N.H.D" VÀ "T.N.L"
                    [21:18 · 02/04] T.N.L: "Đã hòa tan 1 ống vào bình giữ nhiệt của nhà ông Công. Đúng 22:30 sẽ phát tác."
                    [19:42 · 08/04] T.N.L: "Đã nhận gói trà từ shipper Nam và pha sẵn vào trà mới của ông Quân. Xong việc báo lại."
                    [22:40 · 08/04] N.H.D: "Đã ngắt cầu dao tầng 2 trong 90 giây. Đủ 3 nhịp gõ cuối. Không ai còn nợ vụ cháy 2018 nữa."
                    """,
                    "CHAR-02", null, null, true
            ));

            // 5. Evidences + Complete Evidence Graph
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-01", "DOC-01", "Tách trà vỡ V1, máy đếm nhịp kẹt 22:35, dấu giày cỡ 40 & bùn đất sét đỏ",
                    EvidencePurpose.PROVIDE_INFO, "Xác định hiện trường vụ thứ 3 không bị cạy cửa, hung thủ mang ô đen và đi giày rãnh ziczac cỡ 40.", false));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-02", "DOC-02", "Chuỗi 3 ca tử vong cùng liều Aconitine pha trong trà lúc 22:30–22:45",
                    EvidencePurpose.OPEN_NEW_LEAD, "Khẳng định 3 vụ là ám sát liên hoàn có chủ đích, nhắm vào Hội đồng thẩm định 2018.", false));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-03", "DOC-03", "Shipper Nam giao trà cho cô Lan lúc 19:30 & có alibi quán net",
                    EvidencePurpose.ELIMINATE_SUSPECT, "Loại trừ Vũ Hoàng Nam (HYP-03) khỏi danh sách hung thủ trực tiếp.", false));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-04", "DOC-05", "Ủng bảo hộ cỡ 43 đế trơn bác bỏ dấu giày cỡ 40",
                    EvidencePurpose.ELIMINATE_SUSPECT, "Bác bỏ giả thuyết mồi HYP-01 đối với bảo vệ Phạm Quốc Bảo.", true));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-05", "DOC-08", "Tủ dược mất 3 ống Aconitine đúng ca trực Ngọc Lan & mẫu bùn chỉ có sau phòng Hải Đăng",
                    EvidencePurpose.CREATE_CONTRADICTION, "Vạch trần alibi ngồi phòng lưu trữ của Nguyễn Hải Đăng (CHAR-02) và nguồn độc dược từ Trần Ngọc Lan (CHAR-03).", false));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-06", "DOC-09", "Hồ sơ cháy kho 2018 & tin nhắn phối hợp N.H.D - T.N.L",
                    EvidencePurpose.SUPPORT_HYPOTHESIS, "Chứng minh trực tiếp động cơ trả thù và phân công chủ mưu (CHAR-02) - đồng phạm (CHAR-03).", false));

            evidenceService.createRelation(caseId, verId, new RelationCreateRequest(
                    GraphNodeType.EVIDENCE, "EVD-04", GraphNodeType.HYPOTHESIS, "HYP-01",
                    GraphRelationType.REFUTES, "Cỡ ủng 43 đế trơn của ông Bảo không khớp dấu giày rãnh ziczac cỡ 40 tại hiện trường.", "DOC-05"));
            evidenceService.createRelation(caseId, verId, new RelationCreateRequest(
                    GraphNodeType.EVIDENCE, "EVD-03", GraphNodeType.HYPOTHESIS, "HYP-03",
                    GraphRelationType.REFUTES, "Hóa đơn quán Internet chứng minh Vũ Hoàng Nam ở ngoài vào giờ gây án sau khi đã bàn giao gói trà.", "DOC-03"));
            evidenceService.createRelation(caseId, verId, new RelationCreateRequest(
                    GraphNodeType.EVIDENCE, "EVD-05", GraphNodeType.CHARACTER, "CHAR-02",
                    GraphRelationType.CONTRADICTS, "Bùn đất sét đỏ chỉ có ở vườn sau phòng lưu trữ và cầu dao ngắt CAM-01 nằm ngay cạnh phòng Hải Đăng.", "DOC-08"));
            evidenceService.createRelation(caseId, verId, new RelationCreateRequest(
                    GraphNodeType.EVIDENCE, "EVD-06", GraphNodeType.HYPOTHESIS, "HYP-02",
                    GraphRelationType.SUPPORTS, "Tin nhắn mã hóa và động cơ vụ cháy 2018 khẳng định đường dây ám sát của CHAR-02 và CHAR-03.", "DOC-09"));

            // 6. Gameplay: 3 Chapters, 3 Questions, Challenges, 3 Endings
            gameplayService.createChapter(caseId, verId, new ChapterUpsertRequest(
                    "CH-01", 1, "Hiện trường & Chuỗi tử vong",
                    "Bóc niêm phong hiện trường vụ thứ 3, báo cáo pháp y liên hoàn và lời khai shipper đầu mối.", null));
            gameplayService.attachDocument(caseId, "CH-01", verId, new ChapterDocAttachRequest("DOC-01", 1));
            gameplayService.attachDocument(caseId, "CH-01", verId, new ChapterDocAttachRequest("DOC-02", 2));
            gameplayService.attachDocument(caseId, "CH-01", verId, new ChapterDocAttachRequest("DOC-03", 3));

            gameplayService.createChapter(caseId, verId, new ChapterUpsertRequest(
                    "CH-02", 2, "Camera đêm mưa & Thẩm vấn",
                    "Đối chiếu 4 kênh CCTV đêm 08/04 với lời khai nghi phạm để loại trừ hướng điều tra mồi.", null));
            gameplayService.attachDocument(caseId, "CH-02", verId, new ChapterDocAttachRequest("DOC-04", 4));
            gameplayService.attachDocument(caseId, "CH-02", verId, new ChapterDocAttachRequest("DOC-05", 5));
            gameplayService.attachDocument(caseId, "CH-02", verId, new ChapterDocAttachRequest("DOC-06", 6));

            gameplayService.createChapter(caseId, verId, new ChapterUpsertRequest(
                    "CH-03", 3, "Hồ sơ 2018 & Chân tướng chủ mưu",
                    "Khui két hồ sơ lưu trữ, đối soát kho dược và vạch trần kế hoạch ám sát 3 đêm mưa.", null));
            gameplayService.attachDocument(caseId, "CH-03", verId, new ChapterDocAttachRequest("DOC-07", 7));
            gameplayService.attachDocument(caseId, "CH-03", verId, new ChapterDocAttachRequest("DOC-08", 8));
            gameplayService.attachDocument(caseId, "CH-03", verId, new ChapterDocAttachRequest("DOC-09", 9));

            gameplayService.createQuestion(caseId, verId, new QuestionCreateRequest(
                    "CH-01", "QST-01", "Điểm chung gây tử vong trong cả 3 vụ án đêm mưa là gì?",
                    QuestionType.SHORT_TEXT,
                    objectMapper.writeValueAsString(List.of("Đầu độc Aconitine qua đường uống", "Nhồi máu cơ tim tự nhiên", "Ngộ độc khí than")),
                    20));
            gameplayService.createQuestion(caseId, verId, new QuestionCreateRequest(
                    "CH-02", "QST-02", "Tài liệu nào loại trừ trực tiếp ông Phạm Quốc Bảo (CHAR-04)?",
                    QuestionType.SHORT_TEXT,
                    objectMapper.writeValueAsString(List.of("DOC-04", "DOC-05", "DOC-06")),
                    25));
            gameplayService.createQuestion(caseId, verId, new QuestionCreateRequest(
                    "CH-03", "QST-03", "Ai là chủ mưu đứng sau loạt ám sát liên hoàn ba đêm mưa?",
                    QuestionType.SUSPECT_ACCUSATION,
                    objectMapper.writeValueAsString(List.of("CHAR-02", "CHAR-03", "CHAR-04")),
                    35));

            gameplayService.createChallenge(caseId, verId, new ChallengeCreateRequest(
                    "CH-02", "CHL-01", "Bác bỏ nghi phạm mồi trên cầu thang", ChallengeType.CONTRADICTION_HUNT, null));
            gameplayService.createChallenge(caseId, verId, new ChallengeCreateRequest(
                    "CH-03", "CHL-02", "Lật tẩy đồng phạm y tế và chủ mưu lưu trữ", ChallengeType.CONFRONTATION, null));

            gameplayService.createEnding(caseId, verId, new EndingUpsertRequest(
                    "END-01", "Bản án khép lại", EndingTier.TRUE_SOLVE,
                    "Đội điều tra vạch trần toàn bộ đường dây ám sát trả thù vụ cháy 2018, bắt giữ cả chủ mưu và đồng phạm dược lý."));
            gameplayService.createEnding(caseId, verId, new EndingUpsertRequest(
                    "END-02", "Lưới trời còn lọt mắt", EndingTier.PARTIAL_SOLVE,
                    "Đội xác định đúng chủ mưu nhưng chưa ghép đủ bằng chứng tủ độc và tin nhắn đồng phạm."));
            gameplayService.createEnding(caseId, verId, new EndingUpsertRequest(
                    "END-03", "Oan án đêm mưa", EndingTier.WRONG_ACCUSED,
                    "Đội kết luận theo hướng mồi khiến kẻ chủ mưu kịp tiêu hủy hồ sơ cháy kho 2018."));

            // Sealed Vault (Encrypted AES-256-GCM)
            sealedVaultService.storeSolution(caseId, verId, objectMapper.writeValueAsString(Map.of(
                    "trueScenario", "Nguyễn Hải Đăng (CHAR-02) chủ mưu trả thù cho cha mẹ mất trong vụ cháy kho 2018, phối hợp cùng điều dưỡng Trần Ngọc Lan (CHAR-03) đầu độc 3 thành viên Hội đồng bằng Aconitine pha trà.",
                    "culpritCharCode", "CHAR-02",
                    "accompliceCharCodes", List.of("CHAR-03"),
                    "trueMotives", "Trả thù việc Hội đồng 2018 bưng bít nguyên nhân vụ cháy kho làm chết cha mẹ Đăng và thương tật em trai Lan.",
                    "hiddenFacts", List.of("Hải Đăng tự ngắt cầu dao CAM-01 ngay cạnh phòng mình", "Ngọc Lan chiết xuất 3 ống Aconitine bảng A vào các ngày lẻ")
            )));
            sealedVaultService.storeTimeline(caseId, verId, objectMapper.writeValueAsString(List.of(
                    Map.of("timeLabel", "19:30", "actualAction", "Ngọc Lan nhận trà từ Nam và tráo sẵn gói pha Aconitine", "actorCharCode", "CHAR-03"),
                    Map.of("timeLabel", "22:22", "actualAction", "Hải Đăng cầm ô đen từ vườn kho đi vào dãy B bằng giày thể thao cỡ 40", "actorCharCode", "CHAR-02"),
                    Map.of("timeLabel", "22:41", "actualAction", "Hải Đăng ngắt cầu dao hành lang B2 để thoát ra an toàn", "actorCharCode", "CHAR-02")
            )));
            sealedVaultService.storeEvidenceAnswers(caseId, verId, objectMapper.writeValueAsString(Map.of(
                    "QST-01", "Đầu độc Aconitine qua đường uống",
                    "QST-02", "DOC-05",
                    "QST-03", "CHAR-02",
                    "keyContradiction", "EVD-05 bác bỏ alibi của CHAR-02 và vạch trần nguồn độc bảng A từ CHAR-03"
            )));

            String e1Rule = objectMapper.writeValueAsString(Map.of(
                    "requiredAccused", "CHAR-02",
                    "requiredEvidence", "DOC-09",
                    "epilogue", "Nguyễn Hải Đăng cúi đầu nhận tội trước tập hồ sơ cháy kho năm 2018 và đoạn tin nhắn mã hóa cùng điều dưỡng Trần Ngọc Lan. Cả hai bị khởi tố về tội Giết người đặc biệt nghiêm trọng; đồng thời hồ sơ sai phạm năm 2018 cũng được lật lại công khai."
            ));
            String e2Rule = objectMapper.writeValueAsString(Map.of(
                    "requiredAccused", "CHAR-02",
                    "requiredEvidence", "ANY",
                    "epilogue", "Hải Đăng bị bắt giữ vì vết bùn vườn kho và hộp cầu dao hành lang, nhưng do thiếu bằng chứng tin nhắn DOC-09 nên vai trò pha độc của Trần Ngọc Lan phải tiếp tục điều tra bổ sung."
            ));
            String e3Rule = objectMapper.writeValueAsString(Map.of(
                    "requiredAccused", "OTHER",
                    "epilogue", "Phạm Quốc Bảo và Vũ Hoàng Nam đều có chứng cứ ngoại phạm rõ ràng; trong khi đội đang điều tra nhầm hướng thì Hải Đăng đã phi tang nốt ống thuốc cuối cùng."
            ));
            gameplayService.createEndingCondition(caseId, verId, new EndingConditionCreateRequest(
                    "END-01", "COND-01", "CONFRONTATION_MATCH",
                    "Chỉ đúng chủ mưu và cung cấp được tin nhắn / hồ sơ 2018 làm chứng cứ.", e1Rule));
            gameplayService.createEndingCondition(caseId, verId, new EndingConditionCreateRequest(
                    "END-02", "COND-02", "PARTIAL_MATCH",
                    "Xác định đúng chủ mưu nhưng thiếu chứng cứ mắt xích đồng phạm.", e2Rule));
            gameplayService.createEndingCondition(caseId, verId, new EndingConditionCreateRequest(
                    "END-03", "COND-03", "CONFRONTATION_MISMATCH",
                    "Buộc tội sai nghi phạm.", e3Rule));

            sealedVaultService.storeEndingCondition(caseId, verId, "END-01", e1Rule);
            sealedVaultService.storeEndingCondition(caseId, verId, "END-02", e2Rule);
            sealedVaultService.storeEndingCondition(caseId, verId, "END-03", e3Rule);

            // Real Validation, Playtest Simulation, Review, Publish
            playtestService.runAllPersonas(caseId, verId);
            var report = validationService.runFullValidation(caseId, verId);
            if (!report.readyForReview()) {
                log.warn("Seeded case {} did not pass readyForReview gate automatically", SEED_CASE_CODE);
                return;
            }
            reviewQueueService.submitForReview(caseId, verId);

            authenticateAs("case-reviewer", DetectiveRole.REVIEWER);
            reviewQueueService.approveCase(caseId, "Đã kiểm định hoàn chỉnh vụ án mẫu 'Bản Án Ba Đêm Mưa'.");

            authenticateAs("studio-admin", DetectiveRole.ADMIN);
            releaseService.publishCase(caseId);
            log.info("Seeded and published Serial Assassination demo case {} (caseId={})", SEED_CASE_CODE, caseId);
        } catch (Exception ex) {
            log.warn("Could not seed Serial Assassination case {}: {}", SEED_CASE_CODE, ex.getMessage());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void authenticateAs(String username, DetectiveRole role) {
        var auth = new UsernamePasswordAuthenticationToken(
                username,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
