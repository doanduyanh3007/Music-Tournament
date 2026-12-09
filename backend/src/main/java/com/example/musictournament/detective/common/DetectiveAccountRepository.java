package com.example.musictournament.detective.common;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DetectiveAccountRepository extends JpaRepository<DetectiveAccount, Long> {
    Optional<DetectiveAccount> findByUsernameIgnoreCase(String username);
    Optional<DetectiveAccount> findByEmailIgnoreCase(String email);
}
