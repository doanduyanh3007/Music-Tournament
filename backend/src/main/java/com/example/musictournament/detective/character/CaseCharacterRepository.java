package com.example.musictournament.detective.character;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseCharacterRepository extends JpaRepository<CaseCharacter, Long> {
    List<CaseCharacter> findByCaseIdAndVersionIdOrderByCharCodeAsc(Long caseId, Long versionId);
    boolean existsByCaseIdAndVersionIdAndCharCodeIgnoreCase(Long caseId, Long versionId, String charCode);
    long countByCaseIdAndVersionIdAndRoleType(Long caseId, Long versionId, CaseCharacter.CharacterRoleType roleType);
}
