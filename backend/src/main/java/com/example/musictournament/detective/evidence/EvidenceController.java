package com.example.musictournament.detective.evidence;

import com.example.musictournament.detective.evidence.EvidenceService.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin/cases/{caseId}")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class EvidenceController {

    private final EvidenceService evidenceService;

    public EvidenceController(EvidenceService evidenceService) {
        this.evidenceService = evidenceService;
    }

    @GetMapping("/documents")
    public List<DocumentDto> listDocuments(@PathVariable Long caseId, @RequestParam(required = false) Long versionId) {
        return evidenceService.listDocuments(caseId, versionId);
    }

    @PostMapping("/documents")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public DocumentDto createDocument(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody DocumentUpsertRequest req
    ) {
        return evidenceService.createDocument(caseId, versionId, req);
    }

    @PutMapping("/documents/{docId}")
    @PreAuthorize("hasRole('ADMIN')")
    public DocumentDto updateDocument(
            @PathVariable Long caseId,
            @PathVariable Long docId,
            @Valid @RequestBody DocumentUpsertRequest req
    ) {
        return evidenceService.updateDocument(caseId, docId, req);
    }

    @DeleteMapping("/documents/{docId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteDocument(@PathVariable Long caseId, @PathVariable Long docId) {
        evidenceService.deleteDocument(caseId, docId);
    }

    @GetMapping("/evidence")
    public List<EvidenceDto> listEvidence(@PathVariable Long caseId, @RequestParam(required = false) Long versionId) {
        return evidenceService.listEvidence(caseId, versionId);
    }

    @PostMapping("/evidence")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public EvidenceDto createEvidence(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody EvidenceUpsertRequest req
    ) {
        return evidenceService.createEvidence(caseId, versionId, req);
    }

    @PutMapping("/evidence/{evidenceId}")
    @PreAuthorize("hasRole('ADMIN')")
    public EvidenceDto updateEvidence(
            @PathVariable Long caseId,
            @PathVariable Long evidenceId,
            @Valid @RequestBody EvidenceUpsertRequest req
    ) {
        return evidenceService.updateEvidence(caseId, evidenceId, req);
    }

    @DeleteMapping("/evidence/{evidenceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteEvidence(@PathVariable Long caseId, @PathVariable Long evidenceId) {
        evidenceService.deleteEvidence(caseId, evidenceId);
    }

    @GetMapping("/evidence-graph")
    public EvidenceGraphDto getEvidenceGraph(@PathVariable Long caseId, @RequestParam(required = false) Long versionId) {
        return evidenceService.getEvidenceGraph(caseId, versionId);
    }

    @PostMapping("/evidence-graph/relations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public RelationDto createRelation(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody RelationCreateRequest req
    ) {
        return evidenceService.createRelation(caseId, versionId, req);
    }

    @DeleteMapping("/evidence-graph/relations/{relationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteRelation(@PathVariable Long caseId, @PathVariable Long relationId) {
        evidenceService.deleteRelation(caseId, relationId);
    }
}
