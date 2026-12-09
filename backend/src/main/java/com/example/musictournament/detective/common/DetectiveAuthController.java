package com.example.musictournament.detective.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/detective/auth")
public class DetectiveAuthController {

    private final DetectiveAccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final DetectiveTokenService tokenService;

    public DetectiveAuthController(
            DetectiveAccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            DetectiveTokenService tokenService
    ) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    public record LoginRequest(
            @NotBlank(message = "Tên đăng nhập hoặc email không được để trống") String identifier,
            @NotBlank(message = "Mật khẩu không được để trống") String password
    ) {}

    public record AuthResponse(
            String token,
            String username,
            String email,
            String displayName,
            DetectiveRole role
    ) {}

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        String cleanId = request.identifier().trim();
        DetectiveAccount account = accountRepository.findByUsernameIgnoreCase(cleanId)
                .or(() -> accountRepository.findByEmailIgnoreCase(cleanId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tài khoản hoặc mật khẩu không đúng."));

        if (!account.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản đã bị vô hiệu hóa.");
        }

        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tài khoản hoặc mật khẩu không đúng.");
        }

        String token = tokenService.issueToken(account);
        return new AuthResponse(
                token,
                account.getUsername(),
                account.getEmail(),
                account.getDisplayName(),
                account.getRole()
        );
    }

    @GetMapping("/me")
    public Map<String, Object> me(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof DetectivePrincipal principal)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Chưa đăng nhập.");
        }
        return Map.of(
                "accountId", principal.accountId() != null ? principal.accountId() : 0L,
                "username", principal.username(),
                "email", principal.email(),
                "displayName", principal.displayName(),
                "role", principal.role()
        );
    }
}
