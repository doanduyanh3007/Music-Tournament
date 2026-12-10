package com.example.musictournament.detective.multiplayer;

import com.example.musictournament.detective.cases.*;
import com.example.musictournament.detective.cases.PlayerCaseQueryService.*;
import com.example.musictournament.detective.multiplayer.DetectiveHighlight.HighlightVisibility;
import com.example.musictournament.detective.multiplayer.DetectiveRoom.RoomStatus;
import com.example.musictournament.detective.sealed.SealedVaultService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class DetectiveMultiplayerService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();

    private final DetectiveRoomRepository roomRepo;
    private final DetectiveRoomPlayerRepository playerRepo;
    private final DetectiveHighlightRepository highlightRepo;
    private final DetectiveTeamNoteRepository noteRepo;
    private final DetectiveTeamDecisionRepository decisionRepo;
    private final DetectiveConfrontationRepository confrontationRepo;
    private final DetectiveCaseRepository caseRepo;
    private final PlayerCaseQueryService playerCaseQuery;
    private final SealedVaultService sealedVaultService;
    private final ObjectMapper objectMapper;

    public DetectiveMultiplayerService(
            DetectiveRoomRepository roomRepo,
            DetectiveRoomPlayerRepository playerRepo,
            DetectiveHighlightRepository highlightRepo,
            DetectiveTeamNoteRepository noteRepo,
            DetectiveTeamDecisionRepository decisionRepo,
            DetectiveConfrontationRepository confrontationRepo,
            DetectiveCaseRepository caseRepo,
            PlayerCaseQueryService playerCaseQuery,
            SealedVaultService sealedVaultService,
            ObjectMapper objectMapper
    ) {
        this.roomRepo = roomRepo;
        this.playerRepo = playerRepo;
        this.highlightRepo = highlightRepo;
        this.noteRepo = noteRepo;
        this.decisionRepo = decisionRepo;
        this.confrontationRepo = confrontationRepo;
        this.caseRepo = caseRepo;
        this.playerCaseQuery = playerCaseQuery;
        this.sealedVaultService = sealedVaultService;
        this.objectMapper = objectMapper;
    }

    public record CreateRoomRequest(
            @NotNull Long caseId,
            @NotBlank @Size(max = 80) String playerKey,
            @NotBlank @Size(max = 80) String displayName,
            @Size(max = 120) String roomName
    ) {}

    public record JoinRoomRequest(
            @NotBlank @Size(max = 80) String playerKey,
            @NotBlank @Size(max = 80) String displayName
    ) {}

    public record CreateHighlightRequest(
            @NotNull Long roomId,
            @NotBlank String docCode,
            @NotBlank String quoteText,
            String noteText,
            String color,
            @NotNull HighlightVisibility visibility,
            @NotBlank String playerKey,
            @NotBlank String displayName
    ) {}

    public record CreateTeamNoteRequest(
            @NotNull Long roomId,
            @NotBlank @Size(max = 150) String title,
            @NotBlank String content,
            String linkedDocCode,
            String linkedHypothesisCode,
            @NotBlank String playerKey,
            @NotBlank String displayName
    ) {}

    public record TeamDecisionRequest(
            @NotNull Long roomId,
            @NotBlank String chapterCode,
            @NotBlank String questionCode,
            @NotBlank String selectedAnswer,
            @NotBlank String playerKey,
            @NotBlank String displayName
    ) {}

    public record SubmitConfrontationRequest(
            @NotNull Long roomId,
            @NotBlank String accusedCharCode,
            String accompliceCharCodes,
            @NotNull List<String> supportingEvidenceCodes,
            @NotBlank String reasoningSummary,
            @NotBlank String playerKey,
            @NotBlank String displayName
    ) {}

    public record RoomPlayerDto(String playerKey, String displayName, boolean host, Instant joinedAt) {}
    public record HighlightDto(Long id, String docCode, String quoteText, String noteText, String color,
                               HighlightVisibility visibility, String authorName, boolean ownPrivate, Instant createdAt) {}
    public record TeamNoteDto(Long id, String title, String content, String linkedDocCode,
                              String linkedHypothesisCode, String authorName, Instant createdAt) {}
    public record TeamDecisionDto(Long id, String chapterCode, String questionCode, String selectedAnswer,
                                  String proposedByName, List<String> approvedPlayerKeys,
                                  boolean consensusReached, Instant updatedAt) {}
    public record ConfrontationResultDto(Long id, String accusedCharCode, String accompliceCharCodes,
                                         String supportingEvidenceCodes, String reasoningSummary,
                                         String submittedByName, String outcomeTier, int teamScore,
                                         String endingCode, String endingTitle, String epilogue, Instant submittedAt) {}

    public record RoomStateDto(
            Long roomId,
            String roomCode,
            String roomName,
            Long caseId,
            Long lockedVersionId,
            String hostPlayerKey,
            RoomStatus status,
            int currentChapterOrder,
            PlayerCaseDetailDto caseDetail,
            PlayerChapterPackageDto chaptersPackage,
            List<PlayerDocumentDto> documents,
            List<RoomPlayerDto> players,
            List<HighlightDto> highlights,
            List<TeamNoteDto> teamNotes,
            List<TeamDecisionDto> teamDecisions,
            ConfrontationResultDto confrontation
    ) {}

    @Transactional
    public RoomStateDto createRoom(CreateRoomRequest req) {
        DetectiveCase dc = caseRepo.findById(req.caseId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vụ án #" + req.caseId()));
        if (dc.getPublicationStatus() != PublicationStatus.PUBLISHED || dc.getPublishedVersionId() == null) {
            throw new IllegalStateException("Chỉ có thể mở phòng chơi cho vụ án đã phát hành.");
        }

        DetectiveRoom room = new DetectiveRoom();
        room.setRoomCode(generateUniqueRoomCode());
        room.setCaseId(dc.getId());
        room.setLockedVersionId(dc.getPublishedVersionId());
        room.setRoomName(req.roomName() != null && !req.roomName().isBlank()
                ? req.roomName().trim() : "Phòng Điều Tra — " + dc.getCaseCode());
        room.setHostPlayerKey(req.playerKey().trim());
        room.setStatus(RoomStatus.INVESTIGATING);
        room.setCurrentChapterOrder(1);
        room = roomRepo.save(room);

        DetectiveRoomPlayer host = new DetectiveRoomPlayer();
        host.setRoomId(room.getId());
        host.setPlayerKey(req.playerKey().trim());
        host.setDisplayName(req.displayName().trim());
        host.setHost(true);
        playerRepo.save(host);

        return buildRoomState(room, req.playerKey().trim());
    }

    @Transactional
    public RoomStateDto joinRoom(String idOrCode, JoinRoomRequest req) {
        DetectiveRoom room = resolveRoom(idOrCode);
        String key = req.playerKey().trim();
        DetectiveRoomPlayer player = playerRepo.findByRoomIdAndPlayerKey(room.getId(), key)
                .orElseGet(DetectiveRoomPlayer::new);
        player.setRoomId(room.getId());
        player.setPlayerKey(key);
        player.setDisplayName(req.displayName().trim());
        if (player.getId() == null) {
            player.setHost(room.getHostPlayerKey().equals(key));
        }
        playerRepo.save(player);
        return buildRoomState(room, key);
    }

    @Transactional(readOnly = true)
    public RoomStateDto getRoomState(String idOrCode, String viewerPlayerKey) {
        DetectiveRoom room = resolveRoom(idOrCode);
        return buildRoomState(room, viewerPlayerKey != null ? viewerPlayerKey.trim() : "");
    }

    @Transactional
    public RoomStateDto advanceChapter(String idOrCode, String playerKey) {
        DetectiveRoom room = resolveRoom(idOrCode);
        if (!room.getHostPlayerKey().equals(playerKey)) {
            throw new IllegalStateException("Chỉ trưởng phòng mới có quyền mở khóa chặng tiếp theo.");
        }
        var chaptersPackage = playerCaseQuery.getPublishedChapters(room.getCaseId(), room.getLockedVersionId());
        int maxOrder = maxChapterOrder(chaptersPackage);
        if (room.getCurrentChapterOrder() >= maxOrder) {
            return buildRoomState(room, playerKey);
        }

        Set<String> unlockedCodes = unlockedChapterCodes(chaptersPackage, room.getCurrentChapterOrder());
        var requiredQuestions = chaptersPackage.questions().stream()
                .filter(q -> unlockedCodes.contains(q.chapterCode()))
                .toList();
        Map<String, DetectiveTeamDecision> decisionByQuestion = decisionMapForRoom(room.getId());
        long solvedCount = requiredQuestions.stream()
                .filter(q -> isQuestionConsensusReached(q.questionCode(), decisionByQuestion))
                .count();
        if (solvedCount < requiredQuestions.size()) {
            throw new IllegalStateException(
                    "Chưa thể mở khóa chặng tiếp theo: đội phải thống nhất xong toàn bộ nhiệm vụ chặng hiện tại ("
                            + solvedCount + "/" + requiredQuestions.size() + ").");
        }

        room.setCurrentChapterOrder(room.getCurrentChapterOrder() + 1);
        roomRepo.save(room);
        return buildRoomState(room, playerKey);
    }

    @Transactional
    public HighlightDto addHighlight(CreateHighlightRequest req) {
        DetectiveRoom room = resolveRoomById(req.roomId());
        requireMember(room.getId(), req.playerKey());

        DetectiveHighlight h = new DetectiveHighlight();
        h.setRoomId(room.getId());
        h.setDocCode(req.docCode().trim().toUpperCase(Locale.ROOT));
        h.setQuoteText(req.quoteText().trim());
        h.setNoteText(req.noteText() != null ? req.noteText().trim() : null);
        h.setColor(req.color() != null && !req.color().isBlank() ? req.color().trim() : "crimson");
        h.setVisibility(req.visibility());
        h.setAuthorPlayerKey(req.playerKey().trim());
        h.setAuthorName(req.displayName().trim());
        h = highlightRepo.save(h);
        return toHighlightDto(h, req.playerKey().trim());
    }

    @Transactional
    public TeamNoteDto addTeamNote(CreateTeamNoteRequest req) {
        DetectiveRoom room = resolveRoomById(req.roomId());
        requireMember(room.getId(), req.playerKey());

        DetectiveTeamNote note = new DetectiveTeamNote();
        note.setRoomId(room.getId());
        note.setTitle(req.title().trim());
        note.setContent(req.content().trim());
        note.setLinkedDocCode(req.linkedDocCode() != null && !req.linkedDocCode().isBlank()
                ? req.linkedDocCode().trim().toUpperCase(Locale.ROOT) : null);
        note.setLinkedHypothesisCode(req.linkedHypothesisCode() != null && !req.linkedHypothesisCode().isBlank()
                ? req.linkedHypothesisCode().trim().toUpperCase(Locale.ROOT) : null);
        note.setAuthorPlayerKey(req.playerKey().trim());
        note.setAuthorName(req.displayName().trim());
        note = noteRepo.save(note);

        return new TeamNoteDto(note.getId(), note.getTitle(), note.getContent(),
                note.getLinkedDocCode(), note.getLinkedHypothesisCode(), note.getAuthorName(), note.getCreatedAt());
    }

    @Transactional
    public TeamDecisionDto submitOrAgreeDecision(TeamDecisionRequest req) {
        DetectiveRoom room = resolveRoomById(req.roomId());
        requireMember(room.getId(), req.playerKey());
        if (room.getStatus() == RoomStatus.CONFRONTATION_SUBMITTED) {
            throw new IllegalStateException("Phòng đã nộp kết luận đối chất cuối cùng.");
        }

        String qCode = req.questionCode().trim().toUpperCase(Locale.ROOT);
        String pKey = req.playerKey().trim();
        String ans = req.selectedAnswer().trim();

        var chaptersPackage = playerCaseQuery.getPublishedChapters(room.getCaseId(), room.getLockedVersionId());
        Set<String> unlockedCodes = unlockedChapterCodes(chaptersPackage, room.getCurrentChapterOrder());
        var targetQuestion = chaptersPackage.questions().stream()
                .filter(q -> q.questionCode().equalsIgnoreCase(qCode))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Không tìm thấy nhiệm vụ " + qCode + " trong hồ sơ vụ án."));
        if (!unlockedCodes.contains(targetQuestion.chapterCode())) {
            throw new IllegalStateException("Chặng chứa nhiệm vụ " + qCode + " chưa được mở khóa.");
        }

        DetectiveTeamDecision decision = decisionRepo.findByRoomIdAndQuestionCodeIgnoreCase(room.getId(), qCode)
                .orElseGet(DetectiveTeamDecision::new);

        List<String> approvedKeys;
        if (decision.getId() == null || !decision.getSelectedAnswer().equalsIgnoreCase(ans)) {
            decision.setRoomId(room.getId());
            decision.setChapterCode(targetQuestion.chapterCode().toUpperCase(Locale.ROOT));
            decision.setQuestionCode(qCode);
            decision.setSelectedAnswer(ans);
            decision.setProposedByPlayerKey(pKey);
            decision.setProposedByName(req.displayName().trim());
            approvedKeys = new ArrayList<>(List.of(pKey));
        } else {
            approvedKeys = readKeyList(decision.getApprovedPlayerKeysJson());
            if (!approvedKeys.contains(pKey)) {
                approvedKeys.add(pKey);
            }
        }

        long totalPlayers = Math.max(1, playerRepo.countByRoomId(room.getId()));
        boolean consensus = approvedKeys.size() * 2 > totalPlayers;
        decision.setApprovedPlayerKeysJson(writeKeyList(approvedKeys));
        decision.setConsensusReached(consensus);
        decision.setUpdatedAt(Instant.now());
        decision = decisionRepo.save(decision);

        return new TeamDecisionDto(decision.getId(), decision.getChapterCode(), decision.getQuestionCode(),
                decision.getSelectedAnswer(), decision.getProposedByName(), approvedKeys,
                decision.isConsensusReached(), decision.getUpdatedAt());
    }

    @Transactional
    public ConfrontationResultDto submitConfrontation(SubmitConfrontationRequest req) {
        DetectiveRoom room = resolveRoomById(req.roomId());
        requireMember(room.getId(), req.playerKey());
        if (room.getStatus() == RoomStatus.CONFRONTATION_SUBMITTED) {
            throw new IllegalStateException("Đội đã hoàn thành đối chất cho phòng này.");
        }

        var chaptersPackage = playerCaseQuery.getPublishedChapters(room.getCaseId(), room.getLockedVersionId());
        int maxOrder = maxChapterOrder(chaptersPackage);
        if (room.getCurrentChapterOrder() < maxOrder) {
            throw new IllegalStateException(
                    "Chưa thể kết án & đối chất cuối cùng: đội phải mở khóa đến chặng cuối ("
                            + room.getCurrentChapterOrder() + "/" + maxOrder + ").");
        }
        Map<String, DetectiveTeamDecision> decisionByQuestion = decisionMapForRoom(room.getId());
        var allQuestions = chaptersPackage.questions();
        long solvedCount = allQuestions.stream()
                .filter(q -> isQuestionConsensusReached(q.questionCode(), decisionByQuestion))
                .count();
        if (solvedCount < allQuestions.size()) {
            throw new IllegalStateException(
                    "Chưa thể kết án & đối chất cuối cùng: đội cần thống nhất toàn bộ nhiệm vụ các chặng trước ("
                            + solvedCount + "/" + allQuestions.size() + ").");
        }

        Map<String, String> teamAnswers = new LinkedHashMap<>();
        for (DetectiveTeamDecision d : decisionByQuestion.values()) {
            teamAnswers.put(d.getQuestionCode(), d.getSelectedAnswer());
        }
        Set<String> evidenceSet = new LinkedHashSet<>();
        if (req.supportingEvidenceCodes() != null) {
            req.supportingEvidenceCodes().forEach(e -> {
                if (e != null && !e.isBlank()) evidenceSet.add(e.trim().toUpperCase(Locale.ROOT));
            });
        }

        var eval = sealedVaultService.evaluateConfrontation(
                room.getCaseId(),
                room.getLockedVersionId(),
                req.accusedCharCode(),
                evidenceSet,
                teamAnswers
        );

        DetectiveConfrontation c = new DetectiveConfrontation();
        c.setRoomId(room.getId());
        c.setAccusedCharCode(req.accusedCharCode().trim().toUpperCase(Locale.ROOT));
        c.setAccompliceCharCodes(req.accompliceCharCodes() != null ? req.accompliceCharCodes().trim() : null);
        c.setSupportingEvidenceCodes(String.join(",", evidenceSet));
        c.setReasoningSummary(req.reasoningSummary().trim());
        c.setSubmittedByName(req.displayName().trim());
        c.setOutcomeTier(eval.endingTier());
        c.setTeamScore(eval.teamScore());
        c.setEndingCode(eval.endingCode());
        c = confrontationRepo.save(c);

        room.setStatus(RoomStatus.CONFRONTATION_SUBMITTED);
        room.setTeamScore(eval.teamScore());
        room.setResolvedEndingCode(eval.endingCode());
        room.setResolvedEndingTier(eval.endingTier());
        room.setResolvedEndingTitle(eval.endingTitle());
        room.setResolvedEpilogue(eval.epilogue());
        roomRepo.save(room);

        return new ConfrontationResultDto(
                c.getId(), c.getAccusedCharCode(), c.getAccompliceCharCodes(),
                c.getSupportingEvidenceCodes(), c.getReasoningSummary(), c.getSubmittedByName(),
                eval.endingTier(), eval.teamScore(), eval.endingCode(), eval.endingTitle(),
                eval.epilogue(), c.getSubmittedAt()
        );
    }

    private RoomStateDto buildRoomState(DetectiveRoom room, String viewerPlayerKey) {
        Long verId = room.getLockedVersionId();
        var caseDetail = playerCaseQuery.getPublishedCaseDetail(room.getCaseId(), verId);
        var rawChaptersPackage = playerCaseQuery.getPublishedChapters(room.getCaseId(), verId);
        var allDocs = playerCaseQuery.listDocumentsForVersion(room.getCaseId(), verId);

        Set<String> unlockedCodes = unlockedChapterCodes(rawChaptersPackage, room.getCurrentChapterOrder());
        var visibleChapterDocs = rawChaptersPackage.chapterDocuments().stream()
                .filter(cd -> unlockedCodes.contains(cd.chapterCode()))
                .toList();
        var visibleQuestions = rawChaptersPackage.questions().stream()
                .filter(q -> unlockedCodes.contains(q.chapterCode()))
                .toList();
        var visibleChallenges = rawChaptersPackage.challenges().stream()
                .filter(ch -> unlockedCodes.contains(ch.chapterCode()))
                .toList();

        var chaptersPackage = new PlayerChapterPackageDto(
                rawChaptersPackage.caseId(),
                rawChaptersPackage.versionId(),
                rawChaptersPackage.chapters(),
                visibleChapterDocs,
                visibleQuestions,
                visibleChallenges
        );

        Set<String> allMappedDocCodes = new HashSet<>();
        rawChaptersPackage.chapterDocuments().forEach(cd -> allMappedDocCodes.add(cd.docCode()));
        Set<String> unlockedDocCodes = new HashSet<>();
        visibleChapterDocs.forEach(cd -> unlockedDocCodes.add(cd.docCode()));

        List<PlayerDocumentDto> docs = rawChaptersPackage.chapterDocuments().isEmpty()
                ? allDocs
                : allDocs.stream()
                        .filter(d -> unlockedDocCodes.contains(d.docCode()) || !allMappedDocCodes.contains(d.docCode()))
                        .toList();

        List<RoomPlayerDto> players = playerRepo.findByRoomIdOrderByJoinedAtAscIdAsc(room.getId()).stream()
                .map(p -> new RoomPlayerDto(p.getPlayerKey(), p.getDisplayName(), p.isHost(), p.getJoinedAt()))
                .toList();

        List<HighlightDto> highlights = highlightRepo.findByRoomIdOrderByCreatedAtDescIdDesc(room.getId()).stream()
                .filter(h -> h.getVisibility() == HighlightVisibility.SHARED || h.getAuthorPlayerKey().equals(viewerPlayerKey))
                .map(h -> toHighlightDto(h, viewerPlayerKey))
                .toList();

        List<TeamNoteDto> notes = noteRepo.findByRoomIdOrderByCreatedAtDescIdDesc(room.getId()).stream()
                .map(n -> new TeamNoteDto(n.getId(), n.getTitle(), n.getContent(), n.getLinkedDocCode(),
                        n.getLinkedHypothesisCode(), n.getAuthorName(), n.getCreatedAt()))
                .toList();

        List<TeamDecisionDto> decisions = decisionRepo.findByRoomIdOrderByQuestionCodeAsc(room.getId()).stream()
                .map(d -> new TeamDecisionDto(d.getId(), d.getChapterCode(), d.getQuestionCode(),
                        d.getSelectedAnswer(), d.getProposedByName(),
                        readKeyList(d.getApprovedPlayerKeysJson()), d.isConsensusReached(), d.getUpdatedAt()))
                .toList();

        ConfrontationResultDto confrontDto = null;
        if (room.getStatus() == RoomStatus.CONFRONTATION_SUBMITTED) {
            var latest = confrontationRepo.findByRoomIdOrderBySubmittedAtDesc(room.getId()).stream().findFirst().orElse(null);
            if (latest != null) {
                confrontDto = new ConfrontationResultDto(
                        latest.getId(), latest.getAccusedCharCode(), latest.getAccompliceCharCodes(),
                        latest.getSupportingEvidenceCodes(), latest.getReasoningSummary(), latest.getSubmittedByName(),
                        latest.getOutcomeTier(), latest.getTeamScore(), latest.getEndingCode(),
                        room.getResolvedEndingTitle(), room.getResolvedEpilogue(), latest.getSubmittedAt()
                );
            }
        }

        return new RoomStateDto(
                room.getId(), room.getRoomCode(), room.getRoomName(), room.getCaseId(),
                verId, room.getHostPlayerKey(), room.getStatus(), room.getCurrentChapterOrder(),
                caseDetail, chaptersPackage, docs, players, highlights, notes, decisions, confrontDto
        );
    }

    private Set<String> unlockedChapterCodes(PlayerChapterPackageDto chaptersPackage, int currentChapterOrder) {
        Set<String> codes = new LinkedHashSet<>();
        for (var ch : chaptersPackage.chapters()) {
            if (ch.chapterOrder() <= currentChapterOrder) {
                codes.add(ch.chapterCode());
            }
        }
        return codes;
    }

    private int maxChapterOrder(PlayerChapterPackageDto chaptersPackage) {
        return chaptersPackage.chapters().stream()
                .mapToInt(ch -> ch.chapterOrder())
                .max()
                .orElse(1);
    }

    private Map<String, DetectiveTeamDecision> decisionMapForRoom(Long roomId) {
        Map<String, DetectiveTeamDecision> map = new LinkedHashMap<>();
        for (DetectiveTeamDecision d : decisionRepo.findByRoomIdOrderByQuestionCodeAsc(roomId)) {
            map.put(d.getQuestionCode().toUpperCase(Locale.ROOT), d);
        }
        return map;
    }

    private boolean isQuestionConsensusReached(String questionCode, Map<String, DetectiveTeamDecision> decisionByQuestion) {
        DetectiveTeamDecision d = decisionByQuestion.get(questionCode.toUpperCase(Locale.ROOT));
        return d != null && d.isConsensusReached();
    }

    private DetectiveRoom resolveRoom(String idOrCode) {
        if (idOrCode == null || idOrCode.isBlank()) {
            throw new IllegalArgumentException("Thiếu mã phòng hoặc ID phòng.");
        }
        String trimmed = idOrCode.trim();
        if (trimmed.chars().allMatch(Character::isDigit)) {
            return roomRepo.findById(Long.parseLong(trimmed))
                    .or(() -> roomRepo.findByRoomCodeIgnoreCase(trimmed))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng #" + trimmed));
        }
        return roomRepo.findByRoomCodeIgnoreCase(trimmed)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng " + trimmed));
    }

    private DetectiveRoom resolveRoomById(Long roomId) {
        return roomRepo.findById(roomId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng #" + roomId));
    }

    private void requireMember(Long roomId, String playerKey) {
        if (playerRepo.findByRoomIdAndPlayerKey(roomId, playerKey.trim()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn chưa tham gia phòng điều tra này.");
        }
    }

    private HighlightDto toHighlightDto(DetectiveHighlight h, String viewerKey) {
        return new HighlightDto(h.getId(), h.getDocCode(), h.getQuoteText(), h.getNoteText(), h.getColor(),
                h.getVisibility(), h.getAuthorName(),
                h.getVisibility() == HighlightVisibility.PRIVATE && h.getAuthorPlayerKey().equals(viewerKey),
                h.getCreatedAt());
    }

    private String generateUniqueRoomCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
            }
            String code = sb.toString();
            if (!roomRepo.existsByRoomCodeIgnoreCase(code)) return code;
        }
        return "CK" + System.currentTimeMillis() % 10000;
    }

    private List<String> readKeyList(String jsonStr) {
        try {
            return new ArrayList<>(objectMapper.readValue(jsonStr, new TypeReference<List<String>>() {}));
        } catch (Exception ex) {
            return new ArrayList<>();
        }
    }

    private String writeKeyList(List<String> keys) {
        try {
            return objectMapper.writeValueAsString(keys);
        } catch (Exception ex) {
            return "[]";
        }
    }
}
