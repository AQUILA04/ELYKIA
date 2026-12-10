package com.optimize.common.securities.security.oauth2;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKMatcher;
import com.nimbusds.jose.jwk.JWKSelector;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RsaJwkSourceProviderTest {

    @Test
    void generatesEphemeralKeyWhenPemNotConfigured() throws Exception {
        var embedded = new SecurityAuthProperties.EmbeddedProperties();
        embedded.setJwkPrivateKeyPem("");
        embedded.setJwkKeyId("dev-kid");

        var source = RsaJwkSourceProvider.create(embedded);
        List<JWK> keys = source.get(new JWKSelector(new JWKMatcher.Builder().build()), null);

        assertThat(keys).hasSize(1);
        assertThat(keys.get(0).getKeyID()).isEqualTo("dev-kid");
        assertThat(keys.get(0).isPrivate()).isTrue();
    }

    @Test
    void loadsPrimaryPrivateKeyAndPreviousPublicKeyForRotation() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair primary = gen.generateKeyPair();
        KeyPair previous = gen.generateKeyPair();

        String primaryPem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(primary.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
        String previousPubPem = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(previous.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";

        var embedded = new SecurityAuthProperties.EmbeddedProperties();
        embedded.setJwkPrivateKeyPem(primaryPem);
        embedded.setJwkKeyId("kid-v2");
        embedded.setJwkPreviousPublicKeyPem(previousPubPem);
        embedded.setJwkPreviousKeyId("kid-v1");

        var source = RsaJwkSourceProvider.create(embedded);
        List<JWK> keys = source.get(new JWKSelector(new JWKMatcher.Builder().build()), null);

        assertThat(keys).hasSize(2);
        assertThat(keys).extracting(JWK::getKeyID).containsExactlyInAnyOrder("kid-v2", "kid-v1");
        assertThat(keys.stream().filter(k -> "kid-v2".equals(k.getKeyID())).findFirst().orElseThrow().isPrivate()).isTrue();
        assertThat(keys.stream().filter(k -> "kid-v1".equals(k.getKeyID())).findFirst().orElseThrow().isPrivate()).isFalse();
    }
}
