package com.example.musictournament.detective.cases;

import com.example.musictournament.detective.cases.CaseDtos.PlayerCaseSummaryDto;
import com.example.musictournament.detective.character.CharacterService;
import com.example.musictournament.detective.character.CharacterService.CharacterDto;
import com.example.musictournament.detective.character.CharacterService.RelationshipDto;
import com.example.musictournament.detective.evidence.CaseDocument;
import com.example.musictournament.detective.evidence.CaseDocumentRepository;
import com.example.musictournament.detective.gameplay.GameplayService;
import com.example.musictournament.detective.gameplay.GameplayService.*;
import com.example.musictournament.detective.story.StoryService;
import com.example.musictournament.detective.story.StoryService.HypothesisDto;
import com.example.musictournament.detective.timeline.TimelineService;
import com.example.musictournament.detective.timeline.TimelineService.TimelineEventDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class PlayerCaseQueryService {

    private final DetectiveCaseRepository caseRepo;
    private final CaseVersionRepository versionRepo;
    private final CharacterService characterService;
    private final TimelineService timelineService;
    private final StoryService storyService;
    private final GameplayService gameplayService;
    private final CaseDocumentRepository docRepo;

    public PlayerCaseQueryService(
            DetectiveCaseRepository caseRepo,
            CaseVersionRepository versionRepo,
            CharacterService characterService,
            TimelineService timelineService,
            StoryService storyService,
            GameplayService gameplayService,
            CaseDocumentRepository docRepo
    ) {
        this.caseRepo = caseRepo;
        this.versionRepo = versionRepo;
        this.characterService = characterService;
        this.timelineService = timelineService;
        this.storyService = storyService;
        this.gameplayService = gameplayService;
        this.docRepo = docRepo;
    }

    public record PlayerCaseDetailDto(
            PlayerCaseSummaryDto summary,
            List<CharacterDto> characters,
            List<RelationshipDto> relationships,
            List<TimelineEventDto> timelineEvents,
            List<HypothesisDto> hypotheses,
            List<EndingDto> publicEndings
    ) {}

    public record PlayerChapterPackageDto(
            Long caseId,
            Long versionId,
            List<ChapterDto> chapters,
            List<ChapterDocDto> chapterDocuments,
            List<QuestionDto> questions,
            List<ChallengeDto> challenges
    ) {}

    public record PlayerDocumentDto(
            Long id,
            Long caseId,
            Long versionId,
            String docCode,
            CaseDocument.DocumentType docType,
            String title,
            String contentBody,
            String authorCharCode,
            String assetUrl
    ) {}

    @Transactional(readOnly = true)
    public PlayerCaseDetailDto getPublishedCaseDetail(Long caseId, Long requestedVersionId) {
        DetectiveCase dc = findPublishedCaseOrThrow(caseId);
        CaseVersion ver = resolvePlayableVersion(dc, requestedVersionId);
        Long verId = ver.getId();

        var summary = new PlayerCaseSummaryDto(
                dc.getId(), dc.getCaseCode(), dc.getTitle(), dc.getPublicDescription(),
                dc.getContentType(), dc.getDifficulty(), dc.getChapterCount(),
                dc.getSuspectCount(), dc.getEndingCount(), verId, ver.getVersionNumber()
        );

        var gp = gameplayService.getGameplayOverview(caseId, verId);
        return new PlayerCaseDetailDto(
                summary,
                characterService.listCharacters(caseId, verId),
                characterService.listRelationships(caseId, verId),
                timelineService.listEvents(caseId, verId),
                storyService.listHypotheses(caseId, verId),
                gp.endings()
        );
    }

    @Transactional(readOnly = true)
    public PlayerChapterPackageDto getPublishedChapters(Long caseId, Long requestedVersionId) {
        DetectiveCase dc = findPublishedCaseOrThrow(caseId);
        CaseVersion ver = resolvePlayableVersion(dc, requestedVersionId);
        var gp = gameplayService.getGameplayOverview(caseId, ver.getId());
        return new PlayerChapterPackageDto(
                caseId, ver.getId(), gp.chapters(), gp.chapterDocuments(), gp.questions(), gp.challenges()
        );
    }

    @Transactional(readOnly = true)
    public PlayerDocumentDto getPublishedDocument(Long docId) {
        CaseDocument doc = docRepo.findById(docId)
                .filter(CaseDocument::isPublicVisible)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài liệu công khai #" + docId));

        DetectiveCase dc = caseRepo.findById(doc.getCaseId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vụ án."));
        CaseVersion ver = versionRepo.findById(doc.getVersionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản."));

        if (dc.getPublicationStatus() != PublicationStatus.PUBLISHED
                || ver.getStatus() != ProductionStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Tài liệu chưa được phát hành.");
        }

        return new PlayerDocumentDto(
                doc.getId(), doc.getCaseId(), doc.getVersionId(), doc.getDocCode(),
                doc.getDocType(), doc.getTitle(), doc.getContentBody(), doc.getAuthorCharCode(), doc.getAssetUrl()
        );
    }

    @Transactional(readOnly = true)
    public List<PlayerDocumentDto> listDocumentsForVersion(Long caseId, Long versionId) {
        return docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, versionId).stream()
                .filter(CaseDocument::isPublicVisible)
                .map(doc -> new PlayerDocumentDto(
                        doc.getId(), doc.getCaseId(), doc.getVersionId(), doc.getDocCode(),
                        doc.getDocType(), doc.getTitle(), doc.getContentBody(), doc.getAuthorCharCode(), doc.getAssetUrl()
                ))
                .toList();
    }

    private DetectiveCase findPublishedCaseOrThrow(Long caseId) {
        DetectiveCase dc = caseRepo.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vụ án #" + caseId));
        if (dc.getPublicationStatus() != PublicationStatus.PUBLISHED || dc.getPublishedVersionId() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vụ án chưa được phát hành.");
        }
        return dc;
    }

    private CaseVersion resolvePlayableVersion(DetectiveCase dc, Long requestedVersionId) {
        Long verId = requestedVersionId != null ? requestedVersionId : dc.getPublishedVersionId();
        CaseVersion ver = versionRepo.findById(verId)
                .filter(v -> v.getCaseId().equals(dc.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản #" + verId));
        if (ver.getStatus() != ProductionStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Phiên bản chưa được phát hành.");
        }
        return ver;
    }
}
