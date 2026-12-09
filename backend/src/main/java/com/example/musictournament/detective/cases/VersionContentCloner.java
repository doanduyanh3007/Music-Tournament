package com.example.musictournament.detective.cases;

public interface VersionContentCloner {
    void cloneVersionContent(Long caseId, Long sourceVersionId, Long targetVersionId);
}
