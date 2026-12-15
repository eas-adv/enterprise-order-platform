package com.easadv.enterpriseorderplatform.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtDecoderIntegrationTest {

    private static final String ISSUER =
            "http://localhost:8081/realms/enterprise-order-platform";
    private static final String AUDIENCE = "enterprise-order-platform-api";
    private static final String KEY_ID = "jwt-decoder-integration-test-key";

    private static RSAKey signingKey;
    private static HttpServer jwkServer;
    private static String jwkSetUri;

    @BeforeAll
    static void startJwkServer() throws Exception {
        signingKey = new RSAKeyGenerator(2048)
                .keyID(KEY_ID)
                .generate();

        String jwkSetJson = new JWKSet(signingKey.toPublicJWK()).toString();
        byte[] response = jwkSetJson.getBytes(StandardCharsets.UTF_8);

        jwkServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwkServer.createContext("/jwks", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        jwkServer.start();

        jwkSetUri = "http://127.0.0.1:" + jwkServer.getAddress().getPort() + "/jwks";
    }

    @AfterAll
    static void stopJwkServer() {
        if (jwkServer != null) {
            jwkServer.stop(0);
        }
    }

    @Test
    void shouldAcceptValidSignedTokenWithExpectedIssuerAndAudience() throws Exception {
        String token = signedToken(
                signingKey, ISSUER, List.of(AUDIENCE),
                new Date(System.currentTimeMillis() + 300_000)
        );

        assertDoesNotThrow(() -> decoder().decode(token));
    }

    @Test
    void shouldRejectTokenSignedByAnUnknownPrivateKey() throws Exception {
        RSAKey unknownSigningKey = new RSAKeyGenerator(2048)
                .keyID(KEY_ID)
                .generate();

        String token = signedToken(
                unknownSigningKey, ISSUER, List.of(AUDIENCE),
                new Date(System.currentTimeMillis() + 300_000)
        );

        assertThrows(JwtException.class, () -> decoder().decode(token));
    }

    @Test
    void shouldRejectTokenWithWrongIssuer() throws Exception {
        String token = signedToken(
                signingKey, "https://issuer.invalid/", List.of(AUDIENCE),
                new Date(System.currentTimeMillis() + 300_000)
        );

        assertThrows(JwtException.class, () -> decoder().decode(token));
    }

    @Test
    void shouldRejectExpiredToken() throws Exception {
        String token = signedToken(
                signingKey, ISSUER, List.of(AUDIENCE),
                new Date(System.currentTimeMillis() - 300_000)
        );

        assertThrows(JwtException.class, () -> decoder().decode(token));
    }

    @Test
    void shouldRejectTokenWithoutExpectedAudience() throws Exception {
        String token = signedToken(
                signingKey, ISSUER, List.of("account"),
                new Date(System.currentTimeMillis() + 300_000)
        );

        assertThrows(JwtException.class, () -> decoder().decode(token));
    }

    private static JwtDecoder decoder() {
        return new SecurityConfiguration().jwtDecoder(jwkSetUri, ISSUER, AUDIENCE);
    }

    private static String signedToken(
            RSAKey key,
            String issuer,
            List<String> audience,
            Date expiration
    ) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("jwt-decoder-test-subject")
                .audience(audience)
                .issueTime(new Date())
                .expirationTime(expiration)
                .build();

        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(KEY_ID)
                        .build(),
                claims
        );
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
}
