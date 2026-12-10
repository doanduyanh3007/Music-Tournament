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
@Order(4)
public class VietnameseAncestralCaseSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(VietnameseAncestralCaseSeeder.class);
    public static final String SEED_CASE_CODE = "CKAT-VN-01";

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

    public VietnameseAncestralCaseSeeder(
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
                    "Hương Khói Đêm Giỗ Tổ Họ Vũ",
                    "Đêm trước ngày Giỗ Tổ 15/03 Âm lịch tại làng nghề mộc cổ Đông Ngàn (Bắc Bộ), cụ Vũ Đình Khang — Trưởng tộc giữ mộc bản gia phả và giấy tờ khu đất hương hỏa — được phát hiện tử vong trong gian Hậu cung gỗ lim cài then kín từ bên trong, bên cạnh bình gốm Chu Đậu vỡ, chén trà sen và lư trầm còn âm ỉ khói.",
                    ContentType.ORIGINAL_MYSTERY,
                    CaseDifficulty.NORMAL,
                    3,
                    4,
                    3,
                    List.of()
            ));
            Long caseId = detail.summary().id();
            Long verId = detail.summary().currentVersionId();

            // 1. Characters
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-01", "Vũ Đình Khang", CharacterRoleType.VICTIM,
                    "Trưởng tộc họ Vũ · Nghệ nhân mộc cổ truyền",
                    "67 tuổi, người giữ bộ mộc bản gia phả và quyết định giữ nguyên khuôn viên từ đường, kiên quyết phản đối việc chuyển nhượng đất hương hỏa.",
                    "Tử vong trong gian Hậu cung Từ đường vào khoảng 21:40–22:15 tối 11/04/2025.",
                    "/detective-cases/vn-01/char-01-victim.svg"
            ));
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-02", "Vũ Minh Tuấn", CharacterRoleType.SUSPECT,
                    "Cháu đích tôn · Kiến trúc sư dự án du lịch sinh thái",
                    "39 tuổi, đang làm đầu mối liên hệ đối tác muốn thuê hoặc mua khu đất vườn sau từ đường làm khu nghỉ dưỡng cổ truyền.",
                    "Khai ngồi sắp xếp đồ lễ và uống chén rượu thuốc ở nhà ngang suốt từ 21:15 tới 22:30, không bước chân vào Hậu cung.",
                    "/detective-cases/vn-01/char-02-tuan.svg"
            ));
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-03", "Lê Thị Thu Hà", CharacterRoleType.SUSPECT,
                    "Con dâu thứ · Thầy thuốc Đông y làng Đông Ngàn",
                    "35 tuổi, phụ trách phòng mạch gia truyền và lo mua trà sen, trầm hương, thuốc bổ cho cụ Khang dùng trước ngày giỗ.",
                    "Khai pha ấm trà sen rồi mang sang nhà lúc 21:10, đến 21:20 đã về nhà riêng chăm con ốm.",
                    "/detective-cases/vn-01/char-03-ha.svg"
            ));
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-04", "Vũ Quốc Hưng", CharacterRoleType.SUSPECT,
                    "Em họ nạn nhân · Thủ từ trông coi Từ đường",
                    "52 tuổi, giữ chùm chìa khóa cổng tam quan, gần đây vướng nợ nần ngoài làng và từng bị cụ Khang nhắc nhở vì làm thất lạc khóa phụ.",
                    "Camera 21:48 ghi nhận đi ra giếng cổ sau sân, khai chỉ ra nhặt đồ rồi về buồng ngủ.",
                    "/detective-cases/vn-01/char-04-hung.svg"
            ));
            characterService.createCharacter(caseId, verId, new CharacterUpsertRequest(
                    "CHAR-05", "Nguyễn Thị Mơ", CharacterRoleType.WITNESS,
                    "Người làm công quả quét dọn Từ đường",
                    "62 tuổi, sống ngay xóm Chùa sát cổng tam quan, tối hôm trước lễ thường sang sắp mâm trầu cau cùng cụ Khang.",
                    "Là người phát hiện khe cửa Hậu cung ám khói khét lúc 22:15 và hô hoán phá then cửa vào.",
                    "/detective-cases/vn-01/char-05-mo.svg"
            ));

            characterService.createRelationship(caseId, verId, new RelationshipCreateRequest(
                    "CHAR-02", "CHAR-01", "CONFLICT",
                    "Tuấn nhiều lần thuyết phục cụ Khang ký giấy ủy quyền đất vườn sau để làm khu nghỉ dưỡng nhưng bị gạt phắt ngay chiều 11/04."));
            characterService.createRelationship(caseId, verId, new RelationshipCreateRequest(
                    "CHAR-03", "CHAR-01", "CAREGIVER",
                    "Thu Hà thường kê thang thuốc tâm sen và sắc trà giúp cụ Khang dễ ngủ trước những ngày lễ lớn."));
            characterService.createRelationship(caseId, verId, new RelationshipCreateRequest(
                    "CHAR-04", "CHAR-01", "SUSPICION",
                    "Ông Hưng từng làm mất bộ chìa khóa phụ và bị cụ Khang dọa bàn giao lại trách nhiệm Thủ từ sau Giỗ Tổ."));

            // 2. Public Timeline
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-01", 1, "20:45 · 11/04", null, "Cụ Khang và Tuấn cãi vã chuyện đất hương hỏa",
                    "Trước giờ lên đèn, cụ Khang lớn tiếng từ chối ký giấy ủy quyền tại bàn nước nhà ngang.",
                    "Nhà ngang Từ đường", "CHAR-01,CHAR-02", false));
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-02", 2, "21:10 · 11/04", null, "Thu Hà dâng trà sen và thắp nén trầm đầu",
                    "Con dâu thứ bưng ấm trà sen vào Hậu cung rồi rời cổng chính về nhà lúc 21:20.",
                    "Gian Hậu cung", "CHAR-03,CHAR-01", false));
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-03", 3, "21:35 · 11/04", null, "Tiếng bình gốm vỡ nhẹ bên trong Hậu cung",
                    "Tuấn khai tưởng mèo chạy làm vỡ đồ nhưng không sang xem vì thấy cửa chính khép.",
                    "Sân gạch Từ đường", "CHAR-02", true));
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-04", 4, "21:48 · 11/04", null, "Bóng người lén ra thành giếng cổ",
                    "Camera cổng tam quan ghi cảnh ông Vũ Quốc Hưng cúi giấu bọc vải nhỏ sát thành giếng đá.",
                    "Giếng cổ sân sau", "CHAR-04", true));
            timelineService.createEvent(caseId, verId, new TimelineUpsertRequest(
                    "EVT-05", 5, "22:15 · 11/04", null, "Phát hiện cụ Khang tử vong trong phòng khóa kín",
                    "Bà Mơ ngửi thấy mùi khói hắc lạ lọt ra từ khe cửa Hậu cung, gọi mọi người đẩy cửa vào.",
                    "Gian Hậu cung", "CHAR-05,CHAR-01", false));

            // 3. Hypotheses
            storyService.createHypothesis(caseId, verId, new HypothesisUpsertRequest(
                    "HYP-01", "Đầu độc qua chén trà sen của con dâu Đông y",
                    "Nghi ngờ Lê Thị Thu Hà (CHAR-03) lợi dụng chuyên môn y học pha thuốc độc liều cao vào trà sen của cụ Khang. Tuy nhiên kết quả độc chất học cho thấy hàm lượng an thần chỉ ở mức ngủ nhẹ, không đủ gây tử vong.",
                    "CHAR-03", true));
            storyService.createHypothesis(caseId, verId, new HypothesisUpsertRequest(
                    "HYP-02", "Cái bẫy khí độc CO & chốt cửa dây gai vì đất hương hỏa",
                    "Vũ Minh Tuấn (CHAR-02) lợi dụng trà an thần khiến cụ Khang thiếp đi, bỏ viên nén công nghiệp sinh khí CO nồng độ cao vào lư trầm trong phòng kín rồi dùng dây gai giật then cài cửa sổ hậu từ bên ngoài.",
                    "CHAR-02", true));
            storyService.createHypothesis(caseId, verId, new HypothesisUpsertRequest(
                    "HYP-03", "Thủ từ Vũ Quốc Hưng đột nhập trộm mộc bản trả nợ",
                    "Nghi ngờ ông Hưng dùng chìa khóa phụ mở cửa Hậu cung lúc 21:48. Thực tế bọc vải giấu ở giếng cổ chỉ là chùm chìa khóa phụ mới chuộc từ tiệm cầm đồ.",
                    "CHAR-04", true));

            // 4. Documents (10 Official Vietnamese Case Files)
            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-01", DocumentType.FORENSIC_REPORT, "Biên bản Khám nghiệm Hiện trường Từ đường họ Vũ",
                    """
                    CƠ QUAN: CÔNG AN HUYỆN ĐÔNG NGÀN
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0412-ĐN
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN KHÁM NGHIỆM HIỆN TRƯỜNG
                    PHỤ ĐỀ: (Gian Hậu cung Từ đường họ Vũ - Hồ sơ CKAT-VN-01)
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    I. TÌNH TRẠNG PHÒNG KÍN VÀ CỬA SỔ
                    Hồi 00 giờ 15 phút ngày 12/04/2025, tiến hành khám nghiệm gian Hậu cung gỗ lim (diện tích 14m2, không có lỗ thông gió cơ học, cửa sổ dán giấy dó kín). Cửa chính cài then gỗ từ bên trong, phải dùng xà beng bẩy mạnh mới bật chốt khi bà Mơ hô hoán.
                    Tại ô cửa sổ hậu bên trái, phát hiện một lỗ thủng nhỏ cỡ 3mm trên lớp giấy dó mới rách ngang tầm then cài gỗ, mép chốt gỗ hằn vết ma sát mảnh.
                    II. VẬT CHỨNG THU GIỮ TẠI HIỆN TRƯỜNG
                    | Mã | Mô tả vật chứng | Vị trí phát hiện |
                    | V1 | Chốt gỗ cửa sổ hậu còn dính vài sợi xơ dây gai mảnh đường kính 1.8mm | Cửa sổ hậu bên trái |
                    | V2 | Lư trầm bằng đồng chứa lớp tro xám đen kết dính bất thường, bốc mùi hắc dầu công nghiệp | Bàn thờ tổ gian Hậu cung |
                    | V3 | Bình gốm Chu Đậu vỡ nát cùng vũng nước trà đổ gần chân bàn | Sát bàn nước Hậu cung |
                    | V4 | Chén trà sen còn 1/4 nước | Trên khay gỗ lim |
                    """,
                    "CHAR-01", null, "/detective-cases/vn-01/evd-ancestral-hall.svg", true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-02", DocumentType.AUTOPSY_REPORT, "Biên bản Pháp y & Độc chất Sơ bộ",
                    """
                    CƠ QUAN: PHÒNG KỸ THUẬT HÌNH SỰ TỈNH
                    ĐƠN VỊ: PHÂN VIỆN PHÁP Y
                    SỐ: 112/PY-ĐN
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GIÁM ĐỊNH TỬ THI
                    PHỤ ĐỀ: (Nạn nhân Vũ Đình Khang, sinh năm 1958)
                    NGƯỜI LẬP: Bác sĩ Đỗ Thị Quyên
                    I. KẾT QUẢ GIẢI PHẪU VÀ SINH HÓA
                    1. Không có vết thương cơ học, không có dấu hiệu giằng co hay siết cổ. Thời điểm tử vong ước tính từ 21:45 đến 22:10 đêm 11/04/2025.
                    2. Nồng độ Carboxyhemoglobin (COHb) trong máu đạt 68% — mức tử vong do ngạt khí Carbon Monoxide (CO) cấp tính trong không gian kín.
                    II. ĐỘC CHẤT TRONG CHÉN TRÀ SEN V4
                    Xét nghiệm nước trà và dịch dạ dày ghi nhận có tinh chất hạt tâm sen kết hợp thảo dược củ bình vôi ở liều lượng rất nhẹ (chỉ gây an thần, ngủ sâu trong 20–30 phút, hoàn toàn KHÔNG phải liều gây ngộ độc tử vong).
                    Kết luận pháp y: Nạn nhân thiếp đi vì giấc ngủ sâu rồi tử vong do hít phải khí CO đậm đặc tích tụ trong gian phòng kín.
                    """,
                    "CHAR-01", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-03", DocumentType.WITNESS_STATEMENT, "Biên bản Ghi lời khai Bà Nguyễn Thị Mơ",
                    """
                    CƠ QUAN: CÔNG AN HUYỆN ĐÔNG NGÀN
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0412-LK1
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GHI LỜI KHAI NHÂN CHỨNG
                    PHỤ ĐỀ: (Hồ sơ CKAT-VN-01)
                    NGƯỜI KHAI: Nguyễn Thị Mơ
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hôm nay, hồi 01:10 ngày 12/04/2025, ghi lời khai của bà Nguyễn Thị Mơ, 62 tuổi, làm công quả tại Từ đường.
                    Hỏi: Bà sang Từ đường lúc nào và thấy những ai tối 11/04?
                    Đáp: Gần 22 giờ 10 tôi mới gánh mâm trầu cau sang chuẩn bị cho sáng sớm Giỗ Tổ. Từ cổng nhìn sang nhà ngang thấy đèn sáng, anh Tuấn cháu đích tôn đang ngồi gục đầu đọc sổ bên chén rượu.
                    Hỏi: Bà phát hiện sự việc ra sao?
                    Đáp: Tôi bước lên thềm Hậu cung định thưa cụ Khang nhưng ngửi thấy mùi khói khét lẹt khác hẳn mùi trầm sạch thường ngày tôi vẫn mua cho cụ. Gọi mãi không thấy trả lời, nhìn qua khe cửa thấy cụ nằm gục dưới nền bên bình gốm vỡ nên tôi hét toáng lên gọi anh Tuấn với chú Hưng sang phá then.
                    Hỏi: Trước đó anh Tuấn có sang bên Hậu cung không?
                    Đáp: Chập tối hai ông cháu cãi nhau to lắm chuyện anh Tuấn đòi bán vườn sau làm khu nghỉ dưỡng. Cụ Khang bảo "Chết tao cũng không ký". Khoảng 21 giờ tôi quét sân thấy anh Tuấn đứng ngay sau hiên cửa sổ Hậu cung cầm cuộn dây gì đó, hỏi thì anh bảo đo lại kích thước mái ngói dột.
                    """,
                    "CHAR-05", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-04", DocumentType.SUSPECT_STATEMENT, "Biên bản Ghi lời khai Vũ Minh Tuấn",
                    """
                    CƠ QUAN: CÔNG AN HUYỆN ĐÔNG NGÀN
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0412-LK2
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GHI LỜI KHAI
                    PHỤ ĐỀ: (Đối tượng liên quan: Vũ Minh Tuấn)
                    NGƯỜI KHAI: Vũ Minh Tuấn
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hỏi: Sau cuộc tranh cãi lúc 20:45, anh đi đâu và làm gì?
                    Đáp: Ông nội tôi tính cố chấp nên tôi chẳng nói thêm, chỉ ngồi bên nhà ngang đối chiếu bản vẽ thiết kế từ 21:15 cho tới lúc bà Mơ kêu cứu. Tôi không hề bước qua bậc cửa Hậu cung tối qua.
                    Hỏi: Bà Mơ khai thấy anh đứng ở hiên sau cửa sổ Hậu cung lúc 21:00 cầm cuộn dây?
                    Đáp: À, tôi là kiến trúc sư, mang dây thước đo thử độ sụt của hàng gạch cổ để tính phương án trùng tu thôi, chứ cửa sổ Hậu cung khóa kín, tôi vào làm sao được.
                    Hỏi: Lúc 21:35 có tiếng bình gốm vỡ, sao anh không sang kiểm tra?
                    Đáp: Tôi tưởng con mèo mướp nhảy lên bàn thờ nên mặc kệ, vả lại ông đang giận tôi không muốn làm phiền.
                    """,
                    "CHAR-02", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-05", DocumentType.SUSPECT_STATEMENT, "Biên bản Ghi lời khai Lê Thị Thu Hà",
                    """
                    CƠ QUAN: CÔNG AN HUYỆN ĐÔNG NGÀN
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0412-LK3
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GHI LỜI KHAI
                    PHỤ ĐỀ: (Đối tượng liên quan: Lê Thị Thu Hà)
                    NGƯỜI KHAI: Lê Thị Thu Hà
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hỏi: Chị có bỏ thuốc gì vào ấm trà sen mang lên lúc 21:10 không?
                    Đáp: Thưa cán bộ, mấy hôm trước Giỗ Tổ cụ Khang mất ngủ triền miên, cụ dặn riêng tôi sao thêm ít tâm sen và lá vông non, củ bình vôi liều rất nhẹ để cụ uống cho dễ chợp mắt tối nay thôi. Tôi thề là liều lượng hoàn toàn lành tính như thang thuốc ngủ thảo dược bình thường tôi vẫn bốc cho người già trong làng!
                    Hỏi: Lúc chị rời đi lúc 21:20, ai vẫn ở khuôn viên Từ đường?
                    Đáp: Anh Tuấn vừa mới ở phía nhà xưởng mộc quay lại sân sau tay xách túi đen gì đó mùi khét hăng như nhựa thông với than, bảo mang đồ sơn sửa hoành phi. Tôi vội về với cháu nhỏ đang sốt nên không để ý.
                    """,
                    "CHAR-03", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-06", DocumentType.SUSPECT_STATEMENT, "Biên bản Ghi lời khai Vũ Quốc Hưng (Thủ từ)",
                    """
                    CƠ QUAN: CÔNG AN HUYỆN ĐÔNG NGÀN
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0412-LK4
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN GHI LỜI KHAI
                    PHỤ ĐỀ: (Đối tượng liên quan: Vũ Quốc Hưng)
                    NGƯỜI KHAI: Vũ Quốc Hưng
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    Hỏi: Camera 21:48 ghi nhận ông lén ra khu giếng cổ giấu bọc gì đó sát thành đá. Hãy khai trung thực!
                    Đáp: Tôi xin nhận lỗi ngay, đừng bắt oan tôi tội giết anh Khang! Tuần trước tôi thua bạc nên lỡ mang cầm bộ chìa khóa đồng phụ ở tiệm cầm đồ đầu xã, hôm nay mới vay nóng bạn bè chuộc lại được.
                    Hỏi: Tại sao lại giấu ở thành giếng mà không trả thẳng?
                    Đáp: Sợ đêm tối anh Khang nhìn thấy bộ khóa cũ bị xước móc sẽ đuổi việc Thủ từ ngay trước mặt họ hàng ngày mai, nên tôi bọc vải giấu tạm khe gạch thành giếng định sáng sớm mai lén đặt lại hộp gỗ. Tôi không hề lại gần cửa Hậu cung lấy một bước!
                    (Cơ quan điều tra xác nhận đã thu hồi bọc vải đúng chỗ ông Hưng khai: bên trong đúng là 01 chùm chìa khóa đồng nguyên vẹn không dấu sử dụng mới, khớp biên bản tiệm cầm đồ.)
                    """,
                    "CHAR-04", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-07", DocumentType.CAMERA_LOG, "Trích xuất Camera Cổng Tam Quan (CAM-01)",
                    """
                    CƠ QUAN: CÔNG AN HUYỆN ĐÔNG NGÀN
                    ĐƠN VỊ: TỔ KỸ THUẬT DỮ LIỆU SỐ
                    SỐ: 25/0412-CAM
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN TRÍCH XUẤT CAMERA
                    PHỤ ĐỀ: (Camera hồng ngoại hướng Sân Tam Quan & Giếng Cổ)
                    NGƯỜI LẬP: Trung úy Nguyễn Văn Hùng
                    | Mốc giờ | Hình ảnh ghi nhận trên CAM-01 | Đánh giá sơ bộ |
                    | 20:58:04 | Vũ Minh Tuấn đi vào từ cổng phụ xách 01 túi nilon đen | Trùng khớp lời khai Thu Hà |
                    | 21:20:31 | Lê Thị Thu Hà dắt xe đạp rời cổng Tam Quan về nhà | Rời hẳn khỏi hiện trường |
                    | 21:48:12 | Vũ Quốc Hưng lén lại gần thành giếng cổ đặt bọc vải nhỏ rồi quay thẳng về buồng | Khớp địa điểm thu hồi chìa khóa phụ, không tiến về Hậu cung |
                    | 21:54:40 | Bóng người mảnh đeo kính lùi khỏi khu vực sau cửa sổ Hậu cung về hướng Nhà ngang | Khớp bóng dáng Vũ Minh Tuấn |
                    """,
                    "CHAR-04", null, "/detective-cases/vn-01/evd-gate-cctv.svg", true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-08", DocumentType.FORENSIC_REPORT, "Giám định Lư Trầm V2 & Dấu vết Cửa Sổ Hậu V1",
                    """
                    CƠ QUAN: PHÒNG KỸ THUẬT HÌNH SỰ TỈNH
                    ĐƠN VỊ: ĐỘI GIÁM ĐỊNH HÓA - VẬT LÝ
                    SỐ: 25/0412-GĐ2
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: KẾT LUẬN GIÁM ĐỊNH VẬT CHỨNG V1 - V2
                    PHỤ ĐỀ: (Phân tích thành phần tro trầm & cơ chế khóa cửa từ bên ngoài)
                    NGƯỜI LẬP: Kỹ sư Phạm Thế Vinh
                    1. Thành phần tro lư trầm V2: Ngoài bột gỗ trầm thông thường, phát hiện tỷ lệ lớn than hoạt tính nén ngậm phụ gia hóa chất công nghiệp đốt cháy chậm tạo lượng khí Carbon Monoxide (CO) đậm đặc gấp 14 lần trầm tự nhiên khi cháy trong phòng đóng kín.
                    2. Cơ chế cài then kín từ bên ngoài (V1): Khảo sát cho thấy với 1 sợi dây gai bện mảnh luồn qua lỗ thủng 3mm trên giấy dó, người đứng bên ngoài hiên hậu hoàn toàn có thể kéo then gỗ gạt vào ngàm khóa rồi rút dứt dây ra ngoài mà không để lại dấu cạy ở cửa chính. Đúng trên mép lỗ giấy dó có dấu vân tay mồ hôi gờ chéo thuộc ngón trỏ phải — đối chiếu khớp 100% Vũ Minh Tuấn (CHAR-02) và trong cốp xe máy của Tuấn thu được cuộn dây gai cùng loại.
                    """,
                    "CHAR-02", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-09", DocumentType.MESSAGE_LOG, "Trích xuất Tin nhắn & Hóa đơn Xưởng Mộc Công Nghiệp",
                    """
                    CƠ QUAN: CÔNG AN HUYỆN ĐÔNG NGÀN
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0412-TN
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: BIÊN BẢN PHỤC HỒI DỮ LIỆU ĐIỆN TỬ
                    PHỤ ĐỀ: (Điện thoại Vũ Minh Tuấn & Hóa đơn giao hàng tối 11/04)
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    I. HÓA ĐƠN MUA HÀNG TẠI CƠ SỞ VẬT TƯ HÓA CHẤT SƠN MÀI (NGÀY 10/04/2025)
                    Người nhận: "Anh Tuấn KTS — Xóm Đông" · Mặt hàng: 02 gói bột phụ gia tạo khói than chậm & 01 cuộn dây gai 2mm (tổng 420.000đ, thanh toán chuyển khoản trực tiếp từ STK cá nhân Vũ Minh Tuấn).
                    II. ĐOẠN TIN NHẮN ĐÃ XÓA TRÊN ZALO CỦA VŨ MINH TUẤN (ĐỐI TÁC ĐẦU TƯ)
                    [19:15 · 11/04] Đối tác Lâm: "Quá 10 giờ sáng mai ngày Giỗ Tổ mà không có chữ ký ủy quyền đất vườn sau từ đường thì bên anh rút cọc, đòi lại luôn 1,8 tỷ đã ứng trước cho chú nhé."
                    [20:52 · 11/04] Vũ Minh Tuấn: "Ông già cứng đầu không chịu ký đâu. Nhưng yên tâm, sau đêm nay tôi là cháu đích tôn duy nhất đứng tên hợp pháp toàn bộ giấy tờ Từ đường. Sáng mai bàn giao mặt bằng đúng hẹn."
                    """,
                    "CHAR-02", null, null, true
            ));

            evidenceService.createDocument(caseId, verId, new DocumentUpsertRequest(
                    "DOC-10", DocumentType.FINANCIAL_RECORD, "Bản thảo Hợp đồng Chuyển nhượng & Biên nhận Đặt cọc 1,8 Tỷ",
                    """
                    CƠ QUAN: CÔNG AN HUYỆN ĐÔNG NGÀN
                    ĐƠN VỊ: ĐỘI ĐIỀU TRA TỔNG HỢP
                    SỐ: 25/0412-TC
                    NGÀY LẬP: Đông Ngàn, ngày 12 tháng 4 năm 2025
                    TIÊU ĐỀ: TÀI LIỆU TÀI CHÍNH THU GIỮ
                    PHỤ ĐỀ: (Tìm thấy trong cặp da kiến trúc sư của Vũ Minh Tuấn)
                    NGƯỜI LẬP: Thượng úy Trần Minh Khoa
                    I. TÓM TẮT TÀI LIỆU
                    1. Bản hợp đồng đặt cọc trị giá 1.800.000.000 đồng ký riêng giữa Vũ Minh Tuấn và Công ty Du lịch X để giao 1.200m2 đất vườn sau Từ đường họ Vũ làm khu nghỉ dưỡng homestay cổ truyền, hạn chót hoàn tất chữ ký Trưởng tộc: 10:00 sáng 12/04/2025 (đúng ngày Giỗ Tổ).
                    2. Tờ giấy ủy quyền thừa kế để trống phần chữ ký của cụ Vũ Đình Khang bị vò nát, góc giấy có viết tay nguệch ngoạc bút mực xanh: "Nếu ông không ký, quyền Trưởng tộc tự khắc về tay đích tôn."
                    """,
                    "CHAR-02", null, null, true
            ));

            // 5. Evidences + Evidence Graph
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-01", "DOC-01", "Lỗ giấy dó 3mm trên cửa sổ hậu, vết xơ dây gai & tro trầm kết dính",
                    EvidencePurpose.PROVIDE_INFO, "Khẳng định gian phòng kín hoàn toàn và có dấu hiệu tác động cơ học từ khe cửa sổ hậu.", false));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-02", "DOC-02", "Nồng độ COHb 68% trong máu & thảo dược an thần liều nhẹ",
                    EvidencePurpose.REFUTE_HYPOTHESIS, "Bác bỏ giả thuyết trà sen có độc chất chết người (HYP-01); nguyên nhân chết là ngạt khí CO lúc ngủ say.", false));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-03", "DOC-06", "Chùm chìa khóa phụ ở giếng đá & xác nhận tiệm cầm đồ",
                    EvidencePurpose.ELIMINATE_SUSPECT, "Loại trừ Vũ Quốc Hưng (CHAR-04 / HYP-03) khỏi danh sách hung thủ trực tiếp.", true));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-04", "DOC-07", "CAM-01 ghi cảnh Tuấn mang túi đen & bóng người rời sau Hậu cung lúc 21:54",
                    EvidencePurpose.CREATE_CONTRADICTION, "Vạch trần lời khai của Vũ Minh Tuấn rằng cả tối chỉ ngồi nhà ngang không lại gần Hậu cung.", false));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-05", "DOC-08", "Dấu vân tay trên lỗ giấy dó + dây gai + viên nén tạo khói CO",
                    EvidencePurpose.SUPPORT_HYPOTHESIS, "Chứng minh trực tiếp cơ chế phòng kín và thủ phạm thực hiện là CHAR-02.", false));
            evidenceService.createEvidence(caseId, verId, new EvidenceUpsertRequest(
                    "EVD-06", "DOC-09", "Tin nhắn Zalo ép giao đất trước sáng Giỗ Tổ & hóa đơn mua chất đốt + dây gai",
                    EvidencePurpose.SUPPORT_HYPOTHESIS, "Làm rõ động cơ 1,8 tỷ và sự chuẩn bị có chủ đích từ trước của Vũ Minh Tuấn.", false));

            evidenceService.createRelation(caseId, verId, new RelationCreateRequest(
                    GraphNodeType.EVIDENCE, "EVD-02", GraphNodeType.HYPOTHESIS, "HYP-01",
                    GraphRelationType.REFUTES, "Trà sen chỉ chứa liều an thần nhẹ, không thể gây tử vong; nguyên nhân chết là ngạt khí CO.", "DOC-02"));
            evidenceService.createRelation(caseId, verId, new RelationCreateRequest(
                    GraphNodeType.EVIDENCE, "EVD-03", GraphNodeType.HYPOTHESIS, "HYP-03",
                    GraphRelationType.REFUTES, "Chìa khóa giấu ngoài giếng không dùng mở Hậu cung; ông Hưng không tiếp cận gian thờ.", "DOC-06"));
            evidenceService.createRelation(caseId, verId, new RelationCreateRequest(
                    GraphNodeType.EVIDENCE, "EVD-04", GraphNodeType.CHARACTER, "CHAR-02",
                    GraphRelationType.CONTRADICTS, "CAM-01 ghi nhận bóng người rời cửa sổ sau Hậu cung lúc 21:54 bác bỏ ngoại phạm ngồi nhà ngang của Tuấn.", "DOC-07"));
            evidenceService.createRelation(caseId, verId, new RelationCreateRequest(
                    GraphNodeType.EVIDENCE, "EVD-05", GraphNodeType.HYPOTHESIS, "HYP-02",
                    GraphRelationType.SUPPORTS, "Vân tay trùng khớp trên lỗ giấy dó và mẫu phụ gia đốt chậm tạo CO khẳng định kịch bản của Tuấn.", "DOC-08"));

            // 6. Gameplay: 3 Chapters, 3 Questions, Challenges, 3 Endings
            gameplayService.createChapter(caseId, verId, new ChapterUpsertRequest(
                    "CH-01", 1, "Hậu cung khóa kín & Đêm Giỗ Tổ",
                    "Tiếp cận hiện trường Từ đường họ Vũ, xem kết quả pháp y ngạt khí CO và lời khai nhân chứng đầu tiên.", null));
            gameplayService.attachDocument(caseId, "CH-01", verId, new ChapterDocAttachRequest("DOC-01", 1));
            gameplayService.attachDocument(caseId, "CH-01", verId, new ChapterDocAttachRequest("DOC-02", 2));
            gameplayService.attachDocument(caseId, "CH-01", verId, new ChapterDocAttachRequest("DOC-03", 3));

            gameplayService.createChapter(caseId, verId, new ChapterUpsertRequest(
                    "CH-02", 2, "Lời khai dòng họ & Camera giếng cổ",
                    "Đối chiếu lời khai của cháu đích tôn, con dâu Đông y và ông Thủ từ với băng trích xuất CAM-01 sân Tam Quan.", null));
            gameplayService.attachDocument(caseId, "CH-02", verId, new ChapterDocAttachRequest("DOC-04", 4));
            gameplayService.attachDocument(caseId, "CH-02", verId, new ChapterDocAttachRequest("DOC-05", 5));
            gameplayService.attachDocument(caseId, "CH-02", verId, new ChapterDocAttachRequest("DOC-06", 6));
            gameplayService.attachDocument(caseId, "CH-02", verId, new ChapterDocAttachRequest("DOC-07", 7));

            gameplayService.createChapter(caseId, verId, new ChapterUpsertRequest(
                    "CH-03", 3, "Bẫy dây gai & Hợp đồng đất hương hỏa",
                    "Giám định tro trầm, vân tay trên lỗ giấy dó, tin nhắn Zalo và bản hợp đồng cọc 1,8 tỷ đồng.", null));
            gameplayService.attachDocument(caseId, "CH-03", verId, new ChapterDocAttachRequest("DOC-08", 8));
            gameplayService.attachDocument(caseId, "CH-03", verId, new ChapterDocAttachRequest("DOC-09", 9));
            gameplayService.attachDocument(caseId, "CH-03", verId, new ChapterDocAttachRequest("DOC-10", 10));

            gameplayService.createQuestion(caseId, verId, new QuestionCreateRequest(
                    "CH-01", "QST-01", "Nguyên nhân trực tiếp dẫn đến cái chết của cụ Vũ Đình Khang là gì?",
                    QuestionType.SHORT_TEXT,
                    objectMapper.writeValueAsString(List.of(
                            "Ngạt khí Carbon Monoxide (CO) trong phòng kín sau khi thiếp ngủ vì trà an thần",
                            "Ngộ độc liều cao độc dược pha trong chén trà sen của con dâu",
                            "Đột quỵ tuổi già tự nhiên không có tác động bên ngoài"
                    )),
                    25));
            gameplayService.createQuestion(caseId, verId, new QuestionCreateRequest(
                    "CH-02", "QST-02", "Tài liệu nào chứng minh ông Thủ từ Vũ Quốc Hưng (CHAR-04) ra giếng cổ lúc 21:48 không liên quan tới án mạng?",
                    QuestionType.SHORT_TEXT,
                    objectMapper.writeValueAsString(List.of("DOC-06", "DOC-04", "DOC-05")),
                    25));
            gameplayService.createQuestion(caseId, verId, new QuestionCreateRequest(
                    "CH-03", "QST-03", "Hung thủ đã tạo hiện trường phòng khóa kín bằng cách nào và do ai thực hiện?",
                    QuestionType.SUSPECT_ACCUSATION,
                    objectMapper.writeValueAsString(List.of(
                            "CHAR-02 (Vũ Minh Tuấn) dùng dây gai luồn qua lỗ giấy dó giật then cửa sổ hậu",
                            "CHAR-04 (Vũ Quốc Hưng) dùng chìa khóa phụ khóa cửa rồi trèo mái ngói ra ngoài",
                            "CHAR-03 (Lê Thị Thu Hà) hẹn cụ tự cài then bên trong để ngủ yên"
                    )),
                    35));

            gameplayService.createChallenge(caseId, verId, new ChallengeCreateRequest(
                    "CH-02", "CHL-01", "Minh oan hướng nghi ngờ Thủ từ giếng cổ", ChallengeType.CONTRADICTION_HUNT, null));
            gameplayService.createChallenge(caseId, verId, new ChallengeCreateRequest(
                    "CH-03", "CHL-02", "Lật tẩy màn kịch cháu đích tôn ép giao đất hương hỏa", ChallengeType.CONFRONTATION, null));

            gameplayService.createEnding(caseId, verId, new EndingUpsertRequest(
                    "END-01", "Khói Trầm Tắt Nguội — Lưới Trời Khó Thoát", EndingTier.TRUE_SOLVE,
                    "Đội điều tra phá vỡ thủ thuật phòng kín dây gai, bảo toàn khu đất hương hỏa từ đường họ Vũ và buộc Vũ Minh Tuấn cúi đầu nhận tội."));
            gameplayService.createEnding(caseId, verId, new EndingUpsertRequest(
                    "END-02", "Vạch Mặt Chủ Mưu Nhưng Còn Thiếu Chứng Cứ Tài Chính", EndingTier.PARTIAL_SOLVE,
                    "Đội chỉ đúng Vũ Minh Tuấn nhưng chưa ghép đủ bằng chứng tin nhắn Zalo và hợp đồng cọc 1,8 tỷ."));
            gameplayService.createEnding(caseId, verId, new EndingUpsertRequest(
                    "END-03", "Oan Án Trước Bàn Thờ Tổ", EndingTier.WRONG_ACCUSED,
                    "Đội bắt nhầm cô con dâu Thu Hà hoặc ông Thủ từ Hưng, khiến Vũ Minh Tuấn kịp xóa dấu vết cuộn dây gai và hợp đồng."));

            // 7. Sealed Vault
            sealedVaultService.storeSolution(caseId, verId, objectMapper.writeValueAsString(Map.of(
                    "trueScenario", "Vũ Minh Tuấn (CHAR-02) bị ép trả nợ cọc 1,8 tỷ cho đối tác nếu không có chữ ký cụ Khang trước sáng Giỗ Tổ. Lợi dụng lúc cụ Khang thiếp ngủ vì liều trà tâm sen nhẹ do con dâu Thu Hà mang sang, Tuấn trút phụ gia cháy chậm tạo CO vào lư trầm trong gian Hậu cung đóng kín rồi dùng sợi dây gai luồn qua lỗ thủng giấy dó trên cửa sổ hậu để gạt then khóa phòng kín.",
                    "culpritCharCode", "CHAR-02",
                    "accompliceCharCodes", List.of(),
                    "trueMotives", "Chiếm đoạt quyền Trưởng tộc và khu đất vườn hương hỏa bán cho đối tác để thoát khoản tiền cọc 1,8 tỷ đồng.",
                    "hiddenFacts", List.of("Vân tay Tuấn hằn ngay lỗ thủng giấy dó 3mm", "Trà sen chỉ có liều ngủ nhẹ không gây tử vong")
            )));
            sealedVaultService.storeTimeline(caseId, verId, objectMapper.writeValueAsString(List.of(
                    Map.of("timeLabel", "21:20", "actualAction", "Thu Hà ra cổng về nhà chăm con, Tuấn lẻn túi hóa chất vào sau Hậu cung", "actorCharCode", "CHAR-02"),
                    Map.of("timeLabel", "21:35", "actualAction", "Cụ Khang thiếp đi, va làm đổ bình gốm Chu Đậu trong lúc khí CO bắt đầu bốc lên", "actorCharCode", "CHAR-01"),
                    Map.of("timeLabel", "21:54", "actualAction", "Tuấn dùng dây gai kéo chốt cửa sổ hậu khóa phòng kín rồi quay về nhà ngang tạo chứng cứ ngoại phạm", "actorCharCode", "CHAR-02")
            )));
            sealedVaultService.storeEvidenceAnswers(caseId, verId, objectMapper.writeValueAsString(Map.of(
                    "QST-01", "Ngạt khí Carbon Monoxide (CO) trong phòng kín sau khi thiếp ngủ vì trà an thần",
                    "QST-02", "DOC-06",
                    "QST-03", "CHAR-02 (Vũ Minh Tuấn) dùng dây gai luồn qua lỗ giấy dó giật then cửa sổ hậu",
                    "keyContradiction", "EVD-04 (CAM-01 lúc 21:54) và vân tay EVD-05 bác bỏ hoàn toàn alibi của Vũ Minh Tuấn"
            )));

            String e1Rule = objectMapper.writeValueAsString(Map.of(
                    "requiredAccused", "CHAR-02",
                    "requiredEvidence", "DOC-08",
                    "epilogue", "Trước kết quả giám định vân tay trên lỗ thủng giấy dó cửa sổ hậu, mẫu tro tạo CO trong lư trầm và đoạn tin nhắn đòi 1,8 tỷ tiền cọc lúc sáng Giỗ Tổ, Vũ Minh Tuấn sụp xuống giữa sân gạch từ đường nhận toàn bộ tội lỗi. Con dâu Thu Hà và ông Thủ từ Vũ Quốc Hưng được minh oan ngay trong sáng lễ Giỗ Tổ họ Vũ."
            ));
            String e2Rule = objectMapper.writeValueAsString(Map.of(
                    "requiredAccused", "CHAR-02",
                    "requiredEvidence", "ANY",
                    "epilogue", "Cơ quan công an tạm giữ Vũ Minh Tuấn dựa trên lời khai ban đầu và camera lúc 21:54, tuy nhiên vẫn phải tiếp tục thu thập thêm kết quả giám định vật lý lư trầm V2 và lỗ giấy dó DOC-08 để hoàn tất hồ sơ khởi tố."
            ));
            String e3Rule = objectMapper.writeValueAsString(Map.of(
                    "requiredAccused", "OTHER",
                    "epilogue", "Trong lúc đội điều tra nghiêng về hướng đầu độc trà sen hoặc trộm chìa khóa ngoài giếng đá, Vũ Minh Tuấn đã kịp phi tang cuộn dây gai và hợp đồng đặt cọc 1,8 tỷ ngay trước giờ lễ Giỗ Tổ."
            ));

            gameplayService.createEndingCondition(caseId, verId, new EndingConditionCreateRequest(
                    "END-01", "COND-01", "CONFRONTATION_MATCH",
                    "Chỉ đúng Vũ Minh Tuấn kèm giám định bẫy dây gai/lư trầm DOC-08 hoặc hợp đồng.", e1Rule));
            gameplayService.createEndingCondition(caseId, verId, new EndingConditionCreateRequest(
                    "END-02", "COND-02", "PARTIAL_MATCH",
                    "Chỉ đúng Vũ Minh Tuấn nhưng chưa đính kèm chứng cứ kỹ thuật cốt lõi.", e2Rule));
            gameplayService.createEndingCondition(caseId, verId, new EndingConditionCreateRequest(
                    "END-03", "COND-03", "CONFRONTATION_MISMATCH",
                    "Buộc tội sai nghi phạm.", e3Rule));

            sealedVaultService.storeEndingCondition(caseId, verId, "END-01", e1Rule);
            sealedVaultService.storeEndingCondition(caseId, verId, "END-02", e2Rule);
            sealedVaultService.storeEndingCondition(caseId, verId, "END-03", e3Rule);

            // 8. Validate, Simulate, Approve & Publish
            playtestService.runAllPersonas(caseId, verId);
            var report = validationService.runFullValidation(caseId, verId);
            if (!report.readyForReview()) {
                log.warn("Seeded case {} did not pass readyForReview gate automatically", SEED_CASE_CODE);
                return;
            }
            reviewQueueService.submitForReview(caseId, verId);

            authenticateAs("case-reviewer", DetectiveRole.REVIEWER);
            reviewQueueService.approveCase(caseId, "Đã kiểm định hoàn chỉnh vụ án Việt Nam 'Hương Khói Đêm Giỗ Tổ Họ Vũ'.");

            authenticateAs("studio-admin", DetectiveRole.ADMIN);
            releaseService.publishCase(caseId);
            log.info("Seeded and published Vietnamese cultural case {} (caseId={})", SEED_CASE_CODE, caseId);
        } catch (Exception ex) {
            log.warn("Could not seed Vietnamese case {}: {}", SEED_CASE_CODE, ex.getMessage());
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
