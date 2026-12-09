package com.example.musictournament.detective.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class DetectiveSecurityConfig {

    private final DetectiveAuthFilter detectiveAuthFilter;
    private final ObjectMapper objectMapper;

    public DetectiveSecurityConfig(DetectiveAuthFilter detectiveAuthFilter, ObjectMapper objectMapper) {
        this.detectiveAuthFilter = detectiveAuthFilter;
        this.objectMapper = objectMapper;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(DetectiveAccountRepository accountRepository) {
        return username -> accountRepository.findByUsernameIgnoreCase(username)
                .map(acc -> User.withUsername(acc.getUsername())
                        .password(acc.getPasswordHash())
                        .roles(acc.getRole().name())
                        .disabled(!acc.isActive())
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("Không tìm thấy tài khoản: " + username));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Detective Auth & Public Player endpoints (published cases only, zero sealed data)
                        .requestMatchers("/api/detective/auth/login").permitAll()
                        .requestMatchers(
                                "/api/detective/cases", "/api/detective/cases/**",
                                "/api/detective/documents/**",
                                "/api/detective/rooms/**",
                                "/api/detective/highlights/**",
                                "/api/detective/team-notes/**",
                                "/api/detective/team-decisions/**",
                                "/api/detective/confrontations/**"
                        ).permitAll()
                        // Detective Case Studio Admin / Reviewer endpoints
                        .requestMatchers("/api/detective/admin/**").hasAnyRole("ADMIN", "REVIEWER")
                        // Sealed Vault strict isolation: Custodian only
                        .requestMatchers("/api/detective/sealed/**").hasRole("CUSTODIAN")
                        // Internal AI endpoints never public
                        .requestMatchers("/internal/ai/**").hasRole("INTERNAL_AI")
                        // Preserve existing MusicTournament, Quiz, H2 console, and static frontend routes
                        .requestMatchers("/api/detective/**").authenticated()
                        .anyRequest().permitAll()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> writeError(
                                res, HttpServletResponse.SC_UNAUTHORIZED,
                                "Chưa xác thực hoặc token Detective không hợp lệ."
                        ))
                        .accessDeniedHandler((req, res, accessEx) -> writeError(
                                res, HttpServletResponse.SC_FORBIDDEN,
                                "Bạn không có quyền truy cập khu vực này."
                        ))
                )
                .addFilterBefore(detectiveAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private void writeError(HttpServletResponse res, int status, String message) throws java.io.IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(objectMapper.writeValueAsString(Map.of("message", message)));
    }
}
