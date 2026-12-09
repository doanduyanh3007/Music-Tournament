package com.example.musictournament.detective.evidence;

import com.example.musictournament.detective.cases.CaseVersionGuardService;
import com.example.musictournament.detective.cases.VersionContentCloner;
import com.example.musictournament.detective.character.CaseCharacterRepository;
import com.example.musictournament.detective.common.CaseAuditService;
import com.example.musictournament.detective.evidence.CaseDocument.DocumentType;
import com.example.musictournament.detective.evidence.CaseEvidence.EvidencePurpose;
import com.example.musictournament.detective.evidence.EvidenceRelation.GraphNodeType;
import com.example.musictournament.detective.evidence.EvidenceRelation.GraphRelationType;
import com.example.musictournament.detective.gameplay.CaseEndingRepository;
import com.example.musictournament.detective.story.CaseHypothesisRepository;
import com.example.musictournament.detective.timeline.CaseTimelineEventRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class EvidenceService implements VersionContentCloner {

    private final CaseDocumentRepository docRepo;
    private final CaseEvidenceRepository evidenceRepo;
    private final EvidenceRelationRepository relationRepo;
    private final CaseCharacterRepository characterRepo;
    private final CaseTimelineEventRepository timelineRepo;
    private final CaseHypothesisRepository hypothesisRepo;
    private final CaseEndingRepository endingRepo;
    private final CaseVersionGuardService versionGuard;
    private final CaseAuditService auditService;

    public EvidenceService(
            CaseDocumentRepository docRepo,
            CaseEvidenceRepository evidenceRepo,
            EvidenceRelationRepository relationRepo,
            CaseCharacterRepository characterRepo,
            CaseTimelineEventRepository timelineRepo,
            CaseHypothesisRepository hypothesisRepo,
            CaseEndingRepository endingRepo,
            CaseVersionGuardService versionGuard,
            CaseAuditService auditService
    ) {
        this.docRepo = docRepo;
        this.evidenceRepo = evidenceRepo;
        this.relationRepo = relationRepo;
        this.characterRepo = characterRepo;
        this.timelineRepo = timelineRepo;
        this.hypothesisRepo = hypothesisRepo;
        this.endingRepo = endingRepo;
        this.versionGuard = versionGuard;
        this.auditService = auditService;
    }

    public record DocumentUpsertRequest(
            @Size(max = 40) String docCode,
            @NotNull DocumentType docType,
            @NotBlank(message = "Tiêu đề tài liệu không được để trống") @Size(max = 200) String title,
            @NotBlank(message = "Nội dung tài liệu không được để trống") String contentBody,
            @Size(max = 40) String authorCharCode,
            String metadataJson,
            @Size(max = 500) String assetUrl,
            boolean publicVisible
    ) {}

    public record DocumentDto(
            Long id,
            Long caseId,
            Long versionId,
            String docCode,
            DocumentType docType,
            String title,
            String contentBody,
            String authorCharCode,
            String metadataJson,
            String assetUrl,
            boolean publicVisible,
            Instant createdAt
    ) {}

    public record EvidenceUpsertRequest(
            @Size(max = 40) String evidenceCode,
            @NotBlank(message = "Mã tài liệu nguồn không được để trống") String docCode,
            @NotBlank(message = "Tên bằng chứng không được để trống") @Size(max = 180) String title,
            @NotNull EvidencePurpose purpose,
            @NotBlank(message = "Tóm tắt giá trị chứng minh không được để trống") String summary,
            boolean redHerring
    ) {}

    public record EvidenceDto(
            Long id,
            Long caseId,
            Long versionId,
            String evidenceCode,
            String docCode,
            String title,
            EvidencePurpose purpose,
            String summary,
            boolean redHerring,
            Instant createdAt
    ) {}

    public record RelationCreateRequest(
            @NotNull GraphNodeType sourceNodeType,
            @NotBlank String sourceNodeCode,
            @NotNull GraphNodeType targetNodeType,
            @NotBlank String targetNodeCode,
            @NotNull GraphRelationType relationType,
            @NotBlank(message = "Lý do liên kết không được để trống") String rationale,
            @NotBlank(message = "Mã tài liệu chứng minh không được để trống") String proofDocCode
    ) {}

    public record RelationDto(
            Long id,
            Long caseId,
            Long versionId,
            GraphNodeType sourceNodeType,
            String sourceNodeCode,
            GraphNodeType targetNodeType,
            String targetNodeCode,
            GraphRelationType relationType,
            String rationale,
            String proofDocCode,
            Instant createdAt
    ) {}

    public record GraphNodeDto(
            String nodeKey,
            GraphNodeType nodeType,
            String nodeCode,
            String label,
            String subtitle
    ) {}

    public record EvidenceGraphDto(
            Long caseId,
            Long versionId,
            List<GraphNodeDto> nodes,
            List<RelationDto> edges
    ) {}

    @Transactional(readOnly = true)
    public List<DocumentDto> listDocuments(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        return docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, ctx.version().getId())
                .stream().map(this::toDocDto).toList();
    }

    @Transactional
    public DocumentDto createDocument(Long caseId, Long versionId, DocumentUpsertRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String code = resolveDocCode(caseId, verId, req.docCode());

        CaseDocument doc = new CaseDocument();
        doc.setCaseId(caseId);
        doc.setVersionId(verId);
        doc.setDocCode(code);
        applyDocFields(doc, caseId, verId, req);
        doc = docRepo.save(doc);

        auditService.record(caseId, verId, "DOCUMENT_CREATED", "case_documents",
                Map.of("docCode", code, "docType", doc.getDocType().name()), false);
        return toDocDto(doc);
    }

    @Transactional
    public DocumentDto updateDocument(Long caseId, Long docId, DocumentUpsertRequest req) {
        CaseDocument doc = docRepo.findById(docId)
                .filter(d -> d.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài liệu #" + docId));
        versionGuard.requireEditableVersion(caseId, doc.getVersionId());
        applyDocFields(doc, caseId, doc.getVersionId(), req);
        doc = docRepo.save(doc);

        auditService.record(caseId, doc.getVersionId(), "DOCUMENT_UPDATED", "case_documents",
                Map.of("docCode", doc.getDocCode()), false);
        return toDocDto(doc);
    }

    @Transactional
    public void deleteDocument(Long caseId, Long docId) {
        CaseDocument doc = docRepo.findById(docId)
                .filter(d -> d.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài liệu #" + docId));
        versionGuard.requireEditableVersion(caseId, doc.getVersionId());
        if (evidenceRepo.existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(caseId, doc.getVersionId(), doc.getDocCode())) {
            throw new IllegalStateException("Tài liệu đang được gắn với bằng chứng. Hãy xóa bằng chứng liên quan trước.");
        }
        docRepo.delete(doc);
    }

    @Transactional(readOnly = true)
    public List<EvidenceDto> listEvidence(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        return evidenceRepo.findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(caseId, ctx.version().getId())
                .stream().map(this::toEvidenceDto).toList();
    }

    @Transactional
    public EvidenceDto createEvidence(Long caseId, Long versionId, EvidenceUpsertRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();
        String code = resolveEvidenceCode(caseId, verId, req.evidenceCode());

        CaseEvidence ev = new CaseEvidence();
        ev.setCaseId(caseId);
        ev.setVersionId(verId);
        ev.setEvidenceCode(code);
        applyEvidenceFields(ev, caseId, verId, req);
        ev = evidenceRepo.save(ev);

        auditService.record(caseId, verId, "EVIDENCE_CREATED", "case_evidence",
                Map.of("evidenceCode", code, "purpose", ev.getPurpose().name()), false);
        return toEvidenceDto(ev);
    }

    @Transactional
    public EvidenceDto updateEvidence(Long caseId, Long evidenceId, EvidenceUpsertRequest req) {
        CaseEvidence ev = evidenceRepo.findById(evidenceId)
                .filter(e -> e.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bằng chứng #" + evidenceId));
        versionGuard.requireEditableVersion(caseId, ev.getVersionId());
        applyEvidenceFields(ev, caseId, ev.getVersionId(), req);
        ev = evidenceRepo.save(ev);

        auditService.record(caseId, ev.getVersionId(), "EVIDENCE_UPDATED", "case_evidence",
                Map.of("evidenceCode", ev.getEvidenceCode()), false);
        return toEvidenceDto(ev);
    }

    @Transactional
    public void deleteEvidence(Long caseId, Long evidenceId) {
        CaseEvidence ev = evidenceRepo.findById(evidenceId)
                .filter(e -> e.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bằng chứng #" + evidenceId));
        versionGuard.requireEditableVersion(caseId, ev.getVersionId());
        evidenceRepo.delete(ev);
    }

    @Transactional(readOnly = true)
    public EvidenceGraphDto getEvidenceGraph(Long caseId, Long versionId) {
        var ctx = versionGuard.requireReadableVersion(caseId, versionId);
        Long verId = ctx.version().getId();

        List<GraphNodeDto> nodes = new ArrayList<>();
        characterRepo.findByCaseIdAndVersionIdOrderByCharCodeAsc(caseId, verId).forEach(c ->
                nodes.add(new GraphNodeDto("CHARACTER:" + c.getCharCode(), GraphNodeType.CHARACTER,
                        c.getCharCode(), c.getName(), c.getRoleType().name())));
        timelineRepo.findByCaseIdAndVersionIdOrderBySequenceOrderAscIdAsc(caseId, verId).forEach(t ->
                nodes.add(new GraphNodeDto("EVENT:" + t.getEventCode(), GraphNodeType.EVENT,
                        t.getEventCode(), t.getTitle(), t.getTimeLabel())));
        docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, verId).forEach(d ->
                nodes.add(new GraphNodeDto("DOCUMENT:" + d.getDocCode(), GraphNodeType.DOCUMENT,
                        d.getDocCode(), d.getTitle(), d.getDocType().name())));
        evidenceRepo.findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(caseId, verId).forEach(e ->
                nodes.add(new GraphNodeDto("EVIDENCE:" + e.getEvidenceCode(), GraphNodeType.EVIDENCE,
                        e.getEvidenceCode(), e.getTitle(), e.getPurpose().name())));
        hypothesisRepo.findByCaseIdAndVersionIdOrderByHypothesisCodeAsc(caseId, verId).forEach(h ->
                nodes.add(new GraphNodeDto("HYPOTHESIS:" + h.getHypothesisCode(), GraphNodeType.HYPOTHESIS,
                        h.getHypothesisCode(), h.getTitle(), "HYPOTHESIS")));
        endingRepo.findByCaseIdAndVersionIdOrderByEndingCodeAsc(caseId, verId).forEach(end ->
                nodes.add(new GraphNodeDto("ENDING:" + end.getEndingCode(), GraphNodeType.ENDING,
                        end.getEndingCode(), end.getTitle(), end.getEndingTier().name())));

        List<RelationDto> edges = relationRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, verId)
                .stream().map(this::toRelDto).toList();

        return new EvidenceGraphDto(caseId, verId, nodes, edges);
    }

    @Transactional
    public RelationDto createRelation(Long caseId, Long versionId, RelationCreateRequest req) {
        var ctx = versionGuard.requireEditableVersion(caseId, versionId);
        Long verId = ctx.version().getId();

        String srcCode = req.sourceNodeCode().trim().toUpperCase(Locale.ROOT);
        String tgtCode = req.targetNodeCode().trim().toUpperCase(Locale.ROOT);
        String proofDoc = req.proofDocCode().trim().toUpperCase(Locale.ROOT);

        if (req.sourceNodeType() == req.targetNodeType() && srcCode.equals(tgtCode)) {
            throw new IllegalArgumentException("Không thể tạo liên kết từ một node tới chính nó.");
        }
        if (!nodeExists(caseId, verId, req.sourceNodeType(), srcCode)) {
            throw new IllegalArgumentException("Node nguồn không tồn tại: " + req.sourceNodeType() + ":" + srcCode);
        }
        if (!nodeExists(caseId, verId, req.targetNodeType(), tgtCode)) {
            throw new IllegalArgumentException("Node đích không tồn tại: " + req.targetNodeType() + ":" + tgtCode);
        }
        if (!docRepo.existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(caseId, verId, proofDoc)) {
            throw new IllegalArgumentException("Tài liệu chứng minh '" + proofDoc + "' không tồn tại.");
        }

        EvidenceRelation rel = new EvidenceRelation();
        rel.setCaseId(caseId);
        rel.setVersionId(verId);
        rel.setSourceNodeType(req.sourceNodeType());
        rel.setSourceNodeCode(srcCode);
        rel.setTargetNodeType(req.targetNodeType());
        rel.setTargetNodeCode(tgtCode);
        rel.setRelationType(req.relationType());
        rel.setRationale(req.rationale().trim());
        rel.setProofDocCode(proofDoc);
        rel = relationRepo.save(rel);

        auditService.record(caseId, verId, "EVIDENCE_GRAPH_EDGE_CREATED", "evidence_relations",
                Map.of("from", req.sourceNodeType() + ":" + srcCode,
                        "to", req.targetNodeType() + ":" + tgtCode,
                        "type", req.relationType().name()), false);
        return toRelDto(rel);
    }

    @Transactional
    public void deleteRelation(Long caseId, Long relationId) {
        EvidenceRelation rel = relationRepo.findById(relationId)
                .filter(r -> r.getCaseId().equals(caseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy liên kết #" + relationId));
        versionGuard.requireEditableVersion(caseId, rel.getVersionId());
        relationRepo.delete(rel);
    }

    @Override
    @Transactional
    public void cloneVersionContent(Long caseId, Long sourceVersionId, Long targetVersionId) {
        for (CaseDocument d : docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, sourceVersionId)) {
            CaseDocument copy = new CaseDocument();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setDocCode(d.getDocCode());
            copy.setDocType(d.getDocType());
            copy.setTitle(d.getTitle());
            copy.setContentBody(d.getContentBody());
            copy.setAuthorCharCode(d.getAuthorCharCode());
            copy.setMetadataJson(d.getMetadataJson());
            copy.setAssetUrl(d.getAssetUrl());
            copy.setPublicVisible(d.isPublicVisible());
            docRepo.save(copy);
        }
        for (CaseEvidence e : evidenceRepo.findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(caseId, sourceVersionId)) {
            CaseEvidence copy = new CaseEvidence();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setEvidenceCode(e.getEvidenceCode());
            copy.setDocCode(e.getDocCode());
            copy.setTitle(e.getTitle());
            copy.setPurpose(e.getPurpose());
            copy.setSummary(e.getSummary());
            copy.setRedHerring(e.isRedHerring());
            evidenceRepo.save(copy);
        }
        for (EvidenceRelation r : relationRepo.findByCaseIdAndVersionIdOrderByIdAsc(caseId, sourceVersionId)) {
            EvidenceRelation copy = new EvidenceRelation();
            copy.setCaseId(caseId);
            copy.setVersionId(targetVersionId);
            copy.setSourceNodeType(r.getSourceNodeType());
            copy.setSourceNodeCode(r.getSourceNodeCode());
            copy.setTargetNodeType(r.getTargetNodeType());
            copy.setTargetNodeCode(r.getTargetNodeCode());
            copy.setRelationType(r.getRelationType());
            copy.setRationale(r.getRationale());
            copy.setProofDocCode(r.getProofDocCode());
            relationRepo.save(copy);
        }
    }

    private boolean nodeExists(Long caseId, Long verId, GraphNodeType type, String code) {
        return switch (type) {
            case CHARACTER -> characterRepo.existsByCaseIdAndVersionIdAndCharCodeIgnoreCase(caseId, verId, code);
            case EVENT -> timelineRepo.existsByCaseIdAndVersionIdAndEventCodeIgnoreCase(caseId, verId, code);
            case DOCUMENT -> docRepo.existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(caseId, verId, code);
            case EVIDENCE -> evidenceRepo.existsByCaseIdAndVersionIdAndEvidenceCodeIgnoreCase(caseId, verId, code);
            case HYPOTHESIS -> hypothesisRepo.existsByCaseIdAndVersionIdAndHypothesisCodeIgnoreCase(caseId, verId, code);
            case ENDING -> endingRepo.existsByCaseIdAndVersionIdAndEndingCodeIgnoreCase(caseId, verId, code);
        };
    }

    private void applyDocFields(CaseDocument doc, Long caseId, Long verId, DocumentUpsertRequest req) {
        doc.setDocType(req.docType());
        doc.setTitle(req.title().trim());
        doc.setContentBody(req.contentBody().trim());
        if (req.authorCharCode() != null && !req.authorCharCode().isBlank()) {
            String author = req.authorCharCode().trim().toUpperCase(Locale.ROOT);
            if (!characterRepo.existsByCaseIdAndVersionIdAndCharCodeIgnoreCase(caseId, verId, author)) {
                throw new IllegalArgumentException("Nhân vật tác giả '" + author + "' không tồn tại ở phiên bản này.");
            }
            doc.setAuthorCharCode(author);
        } else {
            doc.setAuthorCharCode(null);
        }
        doc.setMetadataJson(req.metadataJson());
        doc.setAssetUrl(req.assetUrl() != null ? req.assetUrl().trim() : null);
        doc.setPublicVisible(req.publicVisible());
    }

    private void applyEvidenceFields(CaseEvidence ev, Long caseId, Long verId, EvidenceUpsertRequest req) {
        String docCode = req.docCode().trim().toUpperCase(Locale.ROOT);
        if (!docRepo.existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(caseId, verId, docCode)) {
            throw new IllegalArgumentException("Tài liệu nguồn '" + docCode + "' không tồn tại ở phiên bản này.");
        }
        ev.setDocCode(docCode);
        ev.setTitle(req.title().trim());
        ev.setPurpose(req.purpose());
        ev.setSummary(req.summary().trim());
        ev.setRedHerring(req.redHerring());
    }

    private String resolveDocCode(Long caseId, Long versionId, String requested) {
        if (requested != null && !requested.isBlank()) {
            String clean = requested.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
            if (clean.length() < 2) throw new IllegalArgumentException("Mã tài liệu phải có ít nhất 2 ký tự.");
            if (docRepo.existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(caseId, versionId, clean)) {
                throw new IllegalArgumentException("Mã tài liệu '" + clean + "' đã tồn tại.");
            }
            return clean;
        }
        int seq = docRepo.findByCaseIdAndVersionIdOrderByDocCodeAsc(caseId, versionId).size() + 1;
        String candidate = String.format("DOC-%02d", seq);
        while (docRepo.existsByCaseIdAndVersionIdAndDocCodeIgnoreCase(caseId, versionId, candidate)) {
            seq++;
            candidate = String.format("DOC-%02d", seq);
        }
        return candidate;
    }

    private String resolveEvidenceCode(Long caseId, Long versionId, String requested) {
        if (requested != null && !requested.isBlank()) {
            String clean = requested.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
            if (clean.length() < 2) throw new IllegalArgumentException("Mã bằng chứng phải có ít nhất 2 ký tự.");
            if (evidenceRepo.existsByCaseIdAndVersionIdAndEvidenceCodeIgnoreCase(caseId, versionId, clean)) {
                throw new IllegalArgumentException("Mã bằng chứng '" + clean + "' đã tồn tại.");
            }
            return clean;
        }
        int seq = evidenceRepo.findByCaseIdAndVersionIdOrderByEvidenceCodeAsc(caseId, versionId).size() + 1;
        String candidate = String.format("EVD-%02d", seq);
        while (evidenceRepo.existsByCaseIdAndVersionIdAndEvidenceCodeIgnoreCase(caseId, versionId, candidate)) {
            seq++;
            candidate = String.format("EVD-%02d", seq);
        }
        return candidate;
    }

    private DocumentDto toDocDto(CaseDocument d) {
        return new DocumentDto(d.getId(), d.getCaseId(), d.getVersionId(), d.getDocCode(),
                d.getDocType(), d.getTitle(), d.getContentBody(), d.getAuthorCharCode(),
                d.getMetadataJson(), d.getAssetUrl(), d.isPublicVisible(), d.getCreatedAt());
    }

    private EvidenceDto toEvidenceDto(CaseEvidence e) {
        return new EvidenceDto(e.getId(), e.getCaseId(), e.getVersionId(), e.getEvidenceCode(),
                e.getDocCode(), e.getTitle(), e.getPurpose(), e.getSummary(), e.isRedHerring(), e.getCreatedAt());
    }

    private RelationDto toRelDto(EvidenceRelation r) {
        return new RelationDto(r.getId(), r.getCaseId(), r.getVersionId(), r.getSourceNodeType(),
                r.getSourceNodeCode(), r.getTargetNodeType(), r.getTargetNodeCode(),
                r.getRelationType(), r.getRationale(), r.getProofDocCode(), r.getCreatedAt());
    }
}
