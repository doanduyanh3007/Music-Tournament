package com.example.musictournament.detective.common;

public record DetectivePrincipal(
        Long accountId,
        String username,
        String email,
        String displayName,
        DetectiveRole role
) {}
