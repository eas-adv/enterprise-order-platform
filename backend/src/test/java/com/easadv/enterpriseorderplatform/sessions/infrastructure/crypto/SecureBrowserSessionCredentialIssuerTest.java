package com.easadv.enterpriseorderplatform.sessions.infrastructure.crypto;

import com.easadv.enterpriseorderplatform.sessions.application.contract.IssuedBrowserSessionCredential;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class SecureBrowserSessionCredentialIssuerTest {

    private final SecureBrowserSessionCredentialIssuer issuer =
            new SecureBrowserSessionCredentialIssuer(new SecureRandom());

    @Test
    void shouldIssueUrlSafe256BitCredentialAndSha256Hash() throws Exception {
        IssuedBrowserSessionCredential credential = issuer.issue();

        assertEquals(43, credential.cookieValue().length());
        assertTrue(credential.cookieValue().matches("[A-Za-z0-9_-]{43}"));
        byte[] raw = Base64.getUrlDecoder().decode(credential.cookieValue());
        assertEquals(32, raw.length);
        assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(raw),
                credential.cookieHash());
    }

    @Test
    void shouldIssueIndependentCredentials() {
        IssuedBrowserSessionCredential first = issuer.issue();
        IssuedBrowserSessionCredential second = issuer.issue();

        assertNotEquals(first.cookieValue(), second.cookieValue());
        assertFalse(MessageDigest.isEqual(first.cookieHash(), second.cookieHash()));
    }

    @Test
    void shouldProtectHashFromMutationAndRedactToString() {
        IssuedBrowserSessionCredential credential = issuer.issue();
        byte[] exposedHash = credential.cookieHash();
        exposedHash[0] ^= 0x7f;

        assertFalse(MessageDigest.isEqual(exposedHash, credential.cookieHash()));
        assertFalse(credential.toString().contains(credential.cookieValue()));
        assertFalse(credential.toString().contains(HexFormat.of().formatHex(credential.cookieHash())));
    }
}
