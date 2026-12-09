package com.example.musictournament.detective.sealed;

import com.example.musictournament.detective.common.DetectiveProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class SealedCryptoService {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final DetectiveProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public SealedCryptoService(DetectiveProperties properties) {
        this.properties = properties;
    }

    public String encrypt(String plaintext) {
        if (plaintext == null) {
            throw new IllegalArgumentException("Dữ liệu niêm phong không được null.");
        }
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, deriveAesKey(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            return "v1:" + Base64.getEncoder().encodeToString(iv) + ":"
                    + Base64.getEncoder().encodeToString(ciphertext);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể mã hóa dữ liệu Sealed Vault.", ex);
        }
    }

    public String decrypt(String envelope) {
        if (envelope == null || envelope.isBlank()) {
            throw new IllegalArgumentException("Envelope niêm phong không hợp lệ.");
        }
        String[] parts = envelope.split(":", 3);
        if (parts.length != 3 || !"v1".equals(parts[0])) {
            throw new IllegalArgumentException("Định dạng mã hóa Sealed Vault không hợp lệ.");
        }
        try {
            byte[] iv = Base64.getDecoder().decode(parts[1]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[2]);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, deriveAesKey(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] plainBytes = cipher.doFinal(ciphertext);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể giải mã dữ liệu Sealed Vault (sai khóa hoặc dữ liệu bị sửa đổi).", ex);
        }
    }

    public String sha256Hex(String plaintext) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((plaintext != null ? plaintext : "").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể tính hash SHA-256.", ex);
        }
    }

    private SecretKey deriveAesKey() throws Exception {
        String raw = properties.getSealed().getMasterKey();
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("Thiếu DETECTIVE_SEALED_KEY cho Sealed Vault.");
        }
        byte[] keyBytes = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(keyBytes, "AES");
    }
}
