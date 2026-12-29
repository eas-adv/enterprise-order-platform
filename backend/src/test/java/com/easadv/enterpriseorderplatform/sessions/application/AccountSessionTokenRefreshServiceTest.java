package com.easadv.enterpriseorderplatform.sessions.application;

import com.easadv.enterpriseorderplatform.sessions.application.contract.AccountSessionRefreshLease;
import com.easadv.enterpriseorderplatform.sessions.application.contract.BrowserSessionRepository;
import com.easadv.enterpriseorderplatform.sessions.application.contract.TokenCipher;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient.Outcome;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient.RefreshedTokens;
import com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2.OidcRefreshTokenClient.TokenRefreshException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountSessionTokenRefreshServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");
    private static final String ISSUER = "https://identity.example/realms/enterprise-order-platform-customers";

    private BrowserSessionRepository repository;
    private TokenCipher cipher;
    private ClientRegistrationRepository registrations;
    private OidcRefreshTokenClient refreshClient;
    private AccountSessionTokenRefreshService service;
    private AccountSessionRefreshLease lease;

    @BeforeEach
    void setUp() {
        repository = mock(BrowserSessionRepository.class);
        cipher = mock(TokenCipher.class);
        registrations = mock(ClientRegistrationRepository.class);
        refreshClient = mock(OidcRefreshTokenClient.class);
        service = new AccountSessionTokenRefreshService(
                repository, cipher, registrations, refreshClient,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lease = new AccountSessionRefreshLease(
                UUID.randomUUID(), UUID.randomUUID(), ISSUER, "subject-1",
                "customer-client", "enterprise-order-platform-customers",
                new byte[]{1, 2}, new byte[]{3, 4}, "key-v1",
                NOW.plusSeconds(20), NOW.plusSeconds(1800), 7,
                UUID.randomUUID(), NOW.plusSeconds(30)
        );
        when(repository.findActiveAccessTokenExpiresAt(lease.accountSessionId(), NOW))
                .thenReturn(Optional.of(lease.accessTokenExpiresAt()));
        when(repository.claimRefreshLease(eq(lease.accountSessionId()), any(UUID.class),
                eq(NOW), any(Instant.class))).thenReturn(Optional.of(lease));
        when(cipher.decrypt(any(byte[].class), any(byte[].class)))
                .thenReturn("old-refresh".getBytes());
        when(cipher.encrypt(any(byte[].class), any(byte[].class)))
                .thenReturn(new byte[]{11}, new byte[]{12});
        when(registrations.findByRegistrationId("customer-bff")).thenReturn(registration());
    }

    @Test
    void acquiresRefreshLeaseUsingFreshTimeInsteadOfRequestStartTime() {
        Instant requestStartedAt = NOW.minusSeconds(120);
        when(cipher.activeKeyId()).thenReturn("key-v2");
        when(repository.findActiveAccessTokenExpiresAt(lease.accountSessionId(), requestStartedAt))
                .thenReturn(Optional.of(NOW.minusSeconds(90)));
        when(repository.claimRefreshLease(eq(lease.accountSessionId()), any(UUID.class),
                eq(NOW), eq(NOW.plusSeconds(30)))).thenReturn(Optional.of(lease));
        when(repository.completeTokenRefresh(
                eq(lease.accountSessionId()), eq(lease.leaseId()), eq(lease.rowVersion()),
                any(byte[].class), any(byte[].class), eq("key-v2"),
                any(Instant.class), any(Instant.class), eq(NOW)))
                .thenReturn(true);
        when(refreshClient.refresh(any(ClientRegistration.class), eq("old-refresh")))
                .thenReturn(new RefreshedTokens(
                        "new-access", "new-refresh",
                        NOW.plusSeconds(600), NOW.plusSeconds(2400)));

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), requestStartedAt))
                .isEqualTo(AccountSessionTokenRefreshService.Result.REFRESHED);

        verify(repository).claimRefreshLease(
                eq(lease.accountSessionId()), any(UUID.class), eq(NOW), eq(NOW.plusSeconds(30)));
    }

    @Test
    void persistsBothRotatedTokensUnderTheClaimedLease() {
        when(cipher.activeKeyId()).thenReturn("key-v2");
        when(repository.completeTokenRefresh(
                eq(lease.accountSessionId()), eq(lease.leaseId()), eq(lease.rowVersion()),
                any(byte[].class), any(byte[].class), eq("key-v2"),
                eq(NOW.plusSeconds(600)), eq(NOW.plusSeconds(2400)), any(Instant.class)))
                .thenReturn(true);
        when(refreshClient.refresh(any(ClientRegistration.class), eq("old-refresh")))
                .thenReturn(new RefreshedTokens(
                        "new-access", "new-refresh",
                        NOW.plusSeconds(600), NOW.plusSeconds(2400)));

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), NOW))
                .isEqualTo(AccountSessionTokenRefreshService.Result.REFRESHED);

        verify(repository).completeTokenRefresh(
                eq(lease.accountSessionId()), eq(lease.leaseId()), eq(lease.rowVersion()),
                any(byte[].class), any(byte[].class), eq("key-v2"),
                eq(NOW.plusSeconds(600)), eq(NOW.plusSeconds(2400)), any(Instant.class));
        verify(repository, never()).markReauthenticationRequired(
                any(), any(), anyLong(), any());
        verify(repository, never()).releaseRefreshLease(any(), any());
    }

    @Test
    void ambiguousProviderOutcomeRequiresReauthenticationWithoutReleasingLease() {
        when(refreshClient.refresh(any(ClientRegistration.class), anyString()))
                .thenThrow(new TokenRefreshException(Outcome.AMBIGUOUS, "unknown"));

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), NOW))
                .isEqualTo(AccountSessionTokenRefreshService.Result.REAUTHENTICATION_REQUIRED);

        verify(repository).markReauthenticationRequired(
                eq(lease.accountSessionId()), eq(lease.leaseId()), eq(lease.rowVersion()),
                any(Instant.class));
        verify(repository, never()).releaseRefreshLease(any(), any());
        verify(repository, never()).recordProviderRejection(any(), any(), anyLong(), any());
        verify(repository, never()).completeTokenRefresh(
                any(), any(), anyLong(), any(), any(), anyString(), any(), any(), any());
    }

    @Test
    void invalidGrantRequiresReauthenticationWithoutReleasingLease() {
        when(refreshClient.refresh(any(ClientRegistration.class), anyString()))
                .thenThrow(new TokenRefreshException(Outcome.INVALID_GRANT, "invalid grant"));

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), NOW))
                .isEqualTo(AccountSessionTokenRefreshService.Result.REAUTHENTICATION_REQUIRED);

        verify(repository).markReauthenticationRequired(
                eq(lease.accountSessionId()), eq(lease.leaseId()), eq(lease.rowVersion()),
                any(Instant.class));
        verify(repository, never()).releaseRefreshLease(any(), any());
        verify(repository, never()).recordProviderRejection(any(), any(), anyLong(), any());
        verify(repository, never()).completeTokenRefresh(
                any(), any(), anyLong(), any(), any(), anyString(), any(), any(), any());
    }

    @Test
    void definitiveProviderRejectionStartsCooldownWithoutInvalidatingAccount() {
        when(refreshClient.refresh(any(ClientRegistration.class), anyString()))
                .thenThrow(new TokenRefreshException(Outcome.REJECTED, "rejected"));
        when(repository.recordProviderRejection(
                eq(lease.accountSessionId()), eq(lease.leaseId()), eq(lease.rowVersion()), any(Instant.class)))
                .thenReturn(Optional.of(NOW.plusSeconds(30)));

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), NOW))
                .isEqualTo(AccountSessionTokenRefreshService.Result.PROVIDER_REJECTED);

        verify(repository).recordProviderRejection(
                eq(lease.accountSessionId()), eq(lease.leaseId()), eq(lease.rowVersion()), any(Instant.class));
        verify(repository, never()).releaseRefreshLease(any(), any());
        verify(repository, never()).markReauthenticationRequired(
                any(), any(), anyLong(), any());
    }

    @Test
    void activeProviderCooldownSkipsLeaseClaimAndProviderCall() {
        when(repository.findActiveProviderRetryAfter(lease.accountSessionId(), NOW))
                .thenReturn(Optional.of(NOW.plusSeconds(75)));

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), NOW))
                .isEqualTo(AccountSessionTokenRefreshService.Result.PROVIDER_COOLDOWN);

        verify(repository, never()).claimRefreshLease(any(), any(), any(), any());
        verify(repository, never()).recordProviderRejection(any(), any(), anyLong(), any());
        verifyNoInteractions(refreshClient);
    }

    @Test
    void doesNotCallProviderWhenAccessTokenIsOutsideRefreshWindow() {
        AccountSessionRefreshLease validLease = new AccountSessionRefreshLease(
                lease.accountSessionId(), lease.browserSessionId(), lease.issuer(), lease.subject(),
                lease.clientId(), lease.realm(), lease.accessTokenCiphertext(),
                lease.refreshTokenCiphertext(), lease.encryptionKeyId(),
                NOW.plusSeconds(300), lease.refreshTokenExpiresAt(), lease.rowVersion(),
                lease.leaseId(), lease.leaseUntil());
        when(repository.findActiveAccessTokenExpiresAt(lease.accountSessionId(), NOW))
                .thenReturn(Optional.of(validLease.accessTokenExpiresAt()));
        when(repository.claimRefreshLease(eq(lease.accountSessionId()), any(UUID.class),
                eq(NOW), any(Instant.class))).thenReturn(Optional.of(validLease));

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), NOW))
                .isEqualTo(AccountSessionTokenRefreshService.Result.NOT_REQUIRED);

        verify(repository, never()).claimRefreshLease(any(), any(), any(), any());
        verify(repository, never()).releaseRefreshLease(any(), any());
        verifyNoInteractions(refreshClient);
    }

    @Test
    void expiredRefreshTokenRequiresReauthenticationWithoutCallingProvider() {
        AccountSessionRefreshLease expiredRefreshLease = new AccountSessionRefreshLease(
                lease.accountSessionId(), lease.browserSessionId(), lease.issuer(), lease.subject(),
                lease.clientId(), lease.realm(), lease.accessTokenCiphertext(),
                lease.refreshTokenCiphertext(), lease.encryptionKeyId(),
                lease.accessTokenExpiresAt(), NOW.minusSeconds(1), lease.rowVersion(),
                lease.leaseId(), lease.leaseUntil());
        when(repository.claimRefreshLease(eq(lease.accountSessionId()), any(UUID.class),
                eq(NOW), any(Instant.class))).thenReturn(Optional.of(expiredRefreshLease));

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), NOW))
                .isEqualTo(AccountSessionTokenRefreshService.Result.REAUTHENTICATION_REQUIRED);

        verify(repository).markReauthenticationRequired(
                eq(lease.accountSessionId()), eq(lease.leaseId()), eq(lease.rowVersion()), eq(NOW));
        verifyNoInteractions(refreshClient);
        verify(repository, never()).releaseRefreshLease(any(), any());
    }

    @Test
    void doesNotClaimOrRefreshWhenAccountIsNoLongerTheActiveBrowserIdentity() {
        when(repository.findActiveAccessTokenExpiresAt(lease.accountSessionId(), NOW))
                .thenReturn(Optional.empty());

        assertThat(service.refreshIfExpiring(lease.accountSessionId(), NOW))
                .isEqualTo(AccountSessionTokenRefreshService.Result.SESSION_NOT_ACTIVE);

        verify(repository, never()).claimRefreshLease(any(), any(), any(), any());
        verifyNoInteractions(refreshClient);
    }

    private ClientRegistration registration() {
        return ClientRegistration.withRegistrationId("customer-bff")
                .clientId("customer-client")
                .clientSecret("not-used-in-test")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost/callback")
                .scope("openid", "profile", "email")
                .authorizationUri("https://identity.example/authorize")
                .tokenUri("https://identity.example/token")
                .userInfoUri("https://identity.example/userinfo")
                .userNameAttributeName("sub")
                .issuerUri(ISSUER)
                .clientName("Customer")
                .build();
    }
}
