package com.example.musictournament.detective.common;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class DetectiveTokenService {

    private static final String HMAC_ALG = "HmacSHA256";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final DetectiveProperties properties;
    private final ObjectMapper objectMapper;

    public DetectiveTokenService(DetectiveProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public record TokenClaims(
            Long accountId,
            String username,
            String email,
            String displayName,
            DetectiveRole role,
            long expiresAtEpochSec
    ) {}

    public String issueToken(DetectiveAccount account) {
        try {
            long now = Instant.now().getEpochSecond();
            long exp = now + Math.max(300, properties.getSecurity().getTokenTtlSeconds());

            String headerJson = objectMapper.writeValueAsString(Map.of("alg", "HS256", "typ", "JWT"));
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sub", account.getUsername());
            payload.put("uid", account.getId());
            payload.put("email", account.getEmail());
            payload.put("name", account.getDisplayName());
            payload.put("role", account.getRole().name());
            payload.put("iat", now);
            payload.put("exp", exp);

            String headerPart = URL_ENCODER.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8));
            String payloadPart = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = headerPart + "." + payloadPart;
            String signaturePart = sign(signingInput);
            return signingInput + "." + signaturePart;
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể tạo token xác thực Detective", ex);
        }
    }

    public Optional<TokenClaims> verifyToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            String expectedSig = sign(signingInput);
            if (!MessageDigest.isEqual(
                    expectedSig.getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8))) {
                return Optional.empty();
            }

            byte[] payloadBytes = URL_DECODER.decode(parts[1]);
            Map<String, Object> claims = objectMapper.readValue(payloadBytes, new TypeReference<>() {});
            long exp = ((Number) claims.get("exp")).longValue();
            if (Instant.now().getEpochSecond() > exp) {
                return Optional.empty();
            }

            Long uid = claims.get("uid") != null ? ((Number) claims.get("uid")).longValue() : null;
            String username = String.valueOf(claims.get("sub"));
            String email = claims.get("email") != null ? String.valueOf(claims.get("email")) : username;
            String displayName = claims.get("name") != null ? String.valueOf(claims.get("name")) : username;
            DetectiveRole role = DetectiveRole.valueOf(String.valueOf(claims.get("role")));
            return Optional.of(new TokenClaims(uid, username, email, displayName, role, exp));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private String sign(String signingInput) throws Exception {
        byte[] secretBytes = deriveKeyBytes(properties.getSecurity().getJwtSecret());
        Mac mac = Mac.getInstance(HMAC_ALG);
        mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
        byte[] sig = mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
        return URL_ENCODER.encodeToString(sig);
    }

    private byte[] deriveKeyBytes(String rawSecret) throws Exception {
        String safe = (rawSecret == null || rawSecret.isBlank())
                ? "ckat-detective-dev-fallback-key"
                : rawSecret;
        return MessageDigest.getInstance("SHA-256").digest(safe.getBytes(StandardCharsets.UTF_8));
    }
}
