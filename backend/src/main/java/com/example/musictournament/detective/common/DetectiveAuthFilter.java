package com.example.musictournament.detective.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@Component
public class DetectiveAuthFilter extends OncePerRequestFilter {

    public static final String INTERNAL_AI_HEADER = "X-Internal-AI-Key";

    private final DetectiveTokenService tokenService;
    private final DetectiveProperties properties;

    public DetectiveAuthFilter(DetectiveTokenService tokenService, DetectiveProperties properties) {
        this.tokenService = tokenService;
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();

        if (path.startsWith("/internal/ai/")) {
            String providedKey = request.getHeader(INTERNAL_AI_HEADER);
            String expectedKey = properties.getSecurity().getInternalAiKey();
            if (providedKey != null && expectedKey != null && !expectedKey.isBlank()
                    && MessageDigest.isEqual(
                            providedKey.getBytes(StandardCharsets.UTF_8),
                            expectedKey.getBytes(StandardCharsets.UTF_8))) {
                var auth = new UsernamePasswordAuthenticationToken(
                        "internal-ai-orchestrator",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_INTERNAL_AI"))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            tokenService.verifyToken(token).ifPresent(claims -> {
                var principal = new DetectivePrincipal(
                        claims.accountId(),
                        claims.username(),
                        claims.email(),
                        claims.displayName(),
                        claims.role()
                );
                var auth = new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + claims.role().name()))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            });
        }

        filterChain.doFilter(request, response);
    }
}
