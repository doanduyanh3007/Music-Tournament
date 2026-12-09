package com.example.musictournament.detective;

import com.example.musictournament.detective.common.DetectiveProperties;
import com.example.musictournament.detective.sealed.SealedCryptoService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SealedCryptoServiceTest {

    @Test
    void encryptsAndDecryptsAndDetectsTampering() {
        DetectiveProperties props = new DetectiveProperties();
        props.getSealed().setMasterKey("test-sealed-master-key-32-bytes-ok");
        SealedCryptoService crypto = new SealedCryptoService(props);

        String secretJson = "{\"culprit\":\"SUSPECT_B\",\"motive\":\"Insurance fraud\"}";
        String envelope = crypto.encrypt(secretJson);

        assertThat(envelope).startsWith("v1:");
        assertThat(envelope).doesNotContain("SUSPECT_B");
        assertThat(crypto.decrypt(envelope)).isEqualTo(secretJson);

        String tampered = envelope.substring(0, envelope.length() - 2) + "AA";
        assertThatThrownBy(() -> crypto.decrypt(tampered))
                .isInstanceOf(IllegalStateException.class);
    }
}
