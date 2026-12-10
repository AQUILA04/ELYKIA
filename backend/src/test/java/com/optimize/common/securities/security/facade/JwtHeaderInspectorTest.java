package com.optimize.common.securities.security.facade;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class JwtHeaderInspectorTest {

    @Test
    void inspectsHs256Header() {
        String token = fakeJwt("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        var hint = JwtHeaderInspector.inspect(token);
        assertThat(hint).isPresent();
        assertThat(hint.get().algorithm()).isEqualTo("HS256");
        assertThat(hint.get().isSymmetricHmac()).isTrue();
        assertThat(hint.get().isAsymmetric()).isFalse();
    }

    @Test
    void inspectsRs256WithKid() {
        String token = fakeJwt("{\"alg\":\"RS256\",\"kid\":\"key-1\",\"typ\":\"JWT\"}");
        var hint = JwtHeaderInspector.inspect(token);
        assertThat(hint).isPresent();
        assertThat(hint.get().algorithm()).isEqualTo("RS256");
        assertThat(hint.get().keyId()).isEqualTo("key-1");
        assertThat(hint.get().isAsymmetric()).isTrue();
        assertThat(hint.get().isSymmetricHmac()).isFalse();
    }

    @Test
    void rejectsAlgNoneAndMalformedTokens() {
        assertThat(JwtHeaderInspector.inspect(fakeJwt("{\"alg\":\"none\"}"))).isEmpty();
        assertThat(JwtHeaderInspector.inspect(fakeJwt("{\"alg\":\"NONE\"}"))).isEmpty();
        assertThat(JwtHeaderInspector.inspect("header.payload.")).isEmpty();
        assertThat(JwtHeaderInspector.inspect("not-a-jwt")).isEmpty();
        assertThat(JwtHeaderInspector.inspect("")).isEmpty();
        assertThat(JwtHeaderInspector.inspect(null)).isEmpty();
    }

    private static String fakeJwt(String headerJson) {
        String h = Base64.getUrlEncoder().withoutPadding().encodeToString(headerJson.getBytes(StandardCharsets.UTF_8));
        String p = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"u1\"}".getBytes(StandardCharsets.UTF_8));
        return h + "." + p + ".sig";
    }
}
