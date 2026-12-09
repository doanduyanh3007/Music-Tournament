package com.example.musictournament.detective.character;

import com.example.musictournament.detective.character.CharacterService.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/detective/admin/cases/{caseId}")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class CharacterController {

    private final CharacterService characterService;

    public CharacterController(CharacterService characterService) {
        this.characterService = characterService;
    }

    @GetMapping("/characters")
    public List<CharacterDto> listCharacters(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId
    ) {
        return characterService.listCharacters(caseId, versionId);
    }

    @PostMapping("/characters")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public CharacterDto createCharacter(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody CharacterUpsertRequest req
    ) {
        return characterService.createCharacter(caseId, versionId, req);
    }

    @PutMapping("/characters/{charId}")
    @PreAuthorize("hasRole('ADMIN')")
    public CharacterDto updateCharacter(
            @PathVariable Long caseId,
            @PathVariable Long charId,
            @Valid @RequestBody CharacterUpsertRequest req
    ) {
        return characterService.updateCharacter(caseId, charId, req);
    }

    @DeleteMapping("/characters/{charId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteCharacter(@PathVariable Long caseId, @PathVariable Long charId) {
        characterService.deleteCharacter(caseId, charId);
    }

    @GetMapping("/relationships")
    public List<RelationshipDto> listRelationships(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId
    ) {
        return characterService.listRelationships(caseId, versionId);
    }

    @PostMapping("/relationships")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public RelationshipDto createRelationship(
            @PathVariable Long caseId,
            @RequestParam(required = false) Long versionId,
            @Valid @RequestBody RelationshipCreateRequest req
    ) {
        return characterService.createRelationship(caseId, versionId, req);
    }

    @DeleteMapping("/relationships/{relId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteRelationship(@PathVariable Long caseId, @PathVariable Long relId) {
        characterService.deleteRelationship(caseId, relId);
    }
}
