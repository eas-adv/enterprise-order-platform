package com.easadv.enterpriseorderplatform.security;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.io.InputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URISyntaxException;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
@Import(KeycloakEndToEndIntegrationTest.TestEndpointConfiguration.class)
class KeycloakEndToEndIntegrationTest {

    private static final String REALM = "enterprise-order-platform-customers";
    private static final String STAFF_REALM = "enterprise-order-platform";
    private static final String STAFF_CLIENT_ID = "enterprise-order-platform-web";
    private static final String STAFF_API_AUDIENCE = "enterprise-order-platform-staff-api";
    private static final String CLIENT_ID = "enterprise-order-platform-customers-web";
    private static final String API_AUDIENCE = "enterprise-order-platform-customers-api";
    private static final String REDIRECT_URI = "http://localhost:4200/security-e2e/callback";

    private static final String TEST_USER_ID = UUID.randomUUID().toString();
    private static final String STAFF_TEST_USER_ID = UUID.randomUUID().toString();
    private static final String STAFF_TEST_USERNAME = "e2e-staff-" + UUID.randomUUID().toString().replace("-", "");
    private static final String STAFF_TEST_PASSWORD = UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "");
    private static final String TEST_USERNAME = "e2e-" + UUID.randomUUID().toString().replace("-", "");
    private static final String TEST_PASSWORD = UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "");
    private static final String UNVERIFIED_TEST_USER_ID = UUID.randomUUID().toString();
    private static final String UNVERIFIED_TEST_USERNAME =
            "e2e-unverified-" + UUID.randomUUID().toString().replace("-", "");
    private static final String UNVERIFIED_TEST_PASSWORD = UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "");
    private static final String BOOTSTRAP_ADMIN = "bootstrap-" + UUID.randomUUID().toString().replace("-", "");
    private static final String BOOTSTRAP_PASSWORD = UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "");

    private static final Network TEST_NETWORK = Network.newNetwork();

    @Container
    private static final GenericContainer<?> MAILPIT =
            new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.35.1"))
                    .withNetwork(TEST_NETWORK)
                    .withNetworkAliases("mailpit")
                    .withExposedPorts(1025, 8025)
                    .waitingFor(Wait.forListeningPort());

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:19.0-alpine3.25")
                    .withDatabaseName("enterprise_order_platform")
                    .withUsername("eop_test")
                    .withPassword("eop_test_password");

    @Container
    private static final GenericContainer<?> KEYCLOAK = createKeycloakContainer();

    @AfterAll
    static void closeTestNetwork() {
        TEST_NETWORK.close();
    }

    @DynamicPropertySource
    static void configureRuntime(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.security.customer.issuer-uri", KeycloakEndToEndIntegrationTest::issuerUri);
        registry.add("app.security.customer.jwk-set-uri", KeycloakEndToEndIntegrationTest::jwkSetUri);
        registry.add("app.security.customer.audience", () -> API_AUDIENCE);
        registry.add("app.security.staff.issuer-uri", KeycloakEndToEndIntegrationTest::staffIssuerUri);
        registry.add("app.security.staff.jwk-set-uri", KeycloakEndToEndIntegrationTest::staffJwkSetUri);
        registry.add("app.security.staff.audience", () -> STAFF_API_AUDIENCE);
    }

    @LocalServerPort
    private int backendPort;

    @Test
    void realKeycloakAuthorizationCodePkceTokenMustAuthenticateAgainstLiveBackendHttp() throws Exception {
        String accessToken = obtainAuthorizationCodePkceToken(
                REALM, CLIENT_ID, REDIRECT_URI, TEST_USERNAME, TEST_PASSWORD);

        assertThrows(org.springframework.security.oauth2.jwt.JwtException.class,
                () -> new SecurityConfiguration().jwtDecoder(
                        jwkSetUri(), issuerUri(), STAFF_API_AUDIENCE).decode(accessToken),
                "A customer token must be rejected when validated against the staff audience");

        assertThrows(org.springframework.security.oauth2.jwt.JwtException.class,
                () -> new SecurityConfiguration().jwtDecoder(
                        staffJwkSetUri(), staffIssuerUri(), STAFF_API_AUDIENCE).decode(accessToken),
                "A customer token must not validate with the staff realm keys and issuer");

        com.nimbusds.jwt.SignedJWT decodedToken =
                com.nimbusds.jwt.SignedJWT.parse(accessToken);
        com.nimbusds.jwt.JWTClaimsSet decodedClaims = decodedToken.getJWTClaimsSet();
        assertEquals(
                TEST_USER_ID,
                decodedClaims.getSubject(),
                "Keycloak access token must contain the OIDC subject of the ephemeral user"
        );

        HttpClient backend = HttpClient.newHttpClient();
        HttpResponse<String> accepted = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/security-e2e/principal"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertEquals(200, accepted.statusCode(), accepted.body());
        assertTrue(accepted.body().contains(issuerUri()), "Backend must validate the real Keycloak issuer");
        assertTrue(accepted.body().contains(TEST_USER_ID), "Backend must preserve the issued subject");
        assertTrue(accepted.body().contains("ROLE_CUSTOMER"), "Keycloak realm role must become ROLE_CUSTOMER");
        assertFalse(accepted.body().contains("ROLE_ADMINISTRATOR"),
                "A customer-realm token carrying a staff role must not receive ROLE_ADMINISTRATOR");
        assertTrue(accepted.body().contains(API_AUDIENCE), "Backend must accept the configured API audience");

        HttpResponse<String> deniedAdmin = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/security-e2e/admin"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, deniedAdmin.statusCode(), "A real CUSTOMER token must not pass the ADMINISTRATOR gate");

        HttpResponse<String> customerAccepted = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/security-e2e/customer"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, customerAccepted.statusCode(), customerAccepted.body());

        HttpResponse<String> customerOnboarding = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/customers/me/onboarding"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, customerOnboarding.statusCode(),
                "A real CUSTOMER token must access its own business onboarding endpoint");

        HttpResponse<String> customerDeniedBusinessAdmin = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/admin/customers"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, customerDeniedBusinessAdmin.statusCode(),
                "A real CUSTOMER token must be denied by the business customer-administration endpoint");

        UUID protectedCustomerId = UUID.randomUUID();
        HttpResponse<String> customerDeniedAdminDetail = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/admin/customers/" + protectedCustomerId))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, customerDeniedAdminDetail.statusCode(),
                "A customer-realm token must not read administrator customer details");

        HttpResponse<String> customerDeniedDecisionHistory = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/admin/customers/" + protectedCustomerId + "/decisions"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, customerDeniedDecisionHistory.statusCode(),
                "A customer-realm token must not read administrator lifecycle history");

        for (String action : List.of("approval", "rejection", "suspension", "reactivation")) {
            HttpResponse<String> deniedMutation = postAdminLifecycleMutation(backend, accessToken, action);
            assertEquals(403, deniedMutation.statusCode(),
                    "A customer-realm token carrying a forged ADMINISTRATOR claim must be denied from "
                            + action + "; response=" + deniedMutation.body());
        }

        HttpResponse<String> unauthenticated = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/security-e2e/principal"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(401, unauthenticated.statusCode());
    }

    private HttpResponse<String> postAdminLifecycleMutation(
            HttpClient backend, String accessToken, String action) throws Exception {
        return backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/admin/customers/" + UUID.randomUUID() + "/" + action))
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"reason\":\"forbidden cross-realm mutation\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void customerWithUnverifiedEmailMustNotReceiveAuthorizationCode() throws Exception {
        CookieManager cookies = new LoopbackSecureCookieManager();
        HttpClient keycloak = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        byte[] verifierBytes = new byte[32];
        new SecureRandom().nextBytes(verifierBytes);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes);
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        String state = UUID.randomUUID().toString();
        String nonce = UUID.randomUUID().toString();

        String authorizationQuery = form("client_id", CLIENT_ID)
                + "&" + form("redirect_uri", REDIRECT_URI)
                + "&" + form("response_type", "code")
                + "&" + form("scope", "openid profile email")
                + "&" + form("state", state)
                + "&" + form("nonce", nonce)
                + "&" + form("code_challenge", challenge)
                + "&" + form("code_challenge_method", "S256");
        URI authorizationUri = URI.create(keycloakBaseUrl() + "/realms/" + REALM
                + "/protocol/openid-connect/auth?" + authorizationQuery);

        HttpResponse<String> loginPage = getFollowingRedirects(keycloak, authorizationUri);
        assertEquals(200, loginPage.statusCode(), loginPage.body());
        Matcher actionMatcher = Pattern.compile("action=[\"']([^\"']+)[\"']")
                .matcher(loginPage.body());
        assertTrue(actionMatcher.find(), "Keycloak login form action must be present");

        URI action = authorizationUri.resolve(actionMatcher.group(1).replace("&amp;", "&"));
        String credentials = form("username", UNVERIFIED_TEST_USERNAME)
                + "&" + form("password", UNVERIFIED_TEST_PASSWORD);
        HttpResponse<String> loginResponse = keycloak.send(
                HttpRequest.newBuilder(action)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(credentials))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertTrue(loginResponse.statusCode() == 200
                        || loginResponse.statusCode() == 302
                        || loginResponse.statusCode() == 303,
                "Keycloak must keep an unverified customer in the verification flow; status="
                        + loginResponse.statusCode() + "; response=" + loginResponse.body());

        String location = loginResponse.headers().firstValue("Location").orElse("");
        String verificationEvidence = (location + " " + loginResponse.body()).toLowerCase();
        assertTrue(verificationEvidence.contains("verify")
                        || verificationEvidence.contains("email"),
                "Keycloak must present its email-verification required action for the unverified customer");

        if (!location.isBlank()) {
            URI destination = action.resolve(location);
            Map<String, String> callback = queryParameters(destination);
            assertFalse(destination.toString().startsWith(REDIRECT_URI),
                    "An unverified customer must not be redirected to the OIDC callback");
            assertNull(callback.get("code"),
                    "Keycloak must not issue an authorization code before email verification");
        }
        assertFalse(loginResponse.body().contains("\"access_token\""),
                "The unverified-email response must not contain an access token");
    }

    @Test
    void realStaffKeycloakAuthorizationCodePkceTokenMustAuthenticateAgainstLiveBackendHttp() throws Exception {
        String accessToken = obtainAuthorizationCodePkceToken(
                STAFF_REALM, STAFF_CLIENT_ID, REDIRECT_URI, STAFF_TEST_USERNAME, STAFF_TEST_PASSWORD);

        assertThrows(org.springframework.security.oauth2.jwt.JwtException.class,
                () -> new SecurityConfiguration().jwtDecoder(
                        staffJwkSetUri(), staffIssuerUri(), API_AUDIENCE).decode(accessToken),
                "A staff token must be rejected when validated against the customer audience");

        assertThrows(org.springframework.security.oauth2.jwt.JwtException.class,
                () -> new SecurityConfiguration().jwtDecoder(
                        jwkSetUri(), issuerUri(), API_AUDIENCE).decode(accessToken),
                "A staff token must not validate with the customer realm keys and issuer");

        com.nimbusds.jwt.SignedJWT decodedToken = com.nimbusds.jwt.SignedJWT.parse(accessToken);
        assertEquals(STAFF_TEST_USER_ID, decodedToken.getJWTClaimsSet().getSubject());

        HttpClient backend = HttpClient.newHttpClient();
        HttpResponse<String> accepted = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/security-e2e/principal"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, accepted.statusCode(), accepted.body());
        assertTrue(accepted.body().contains(staffIssuerUri()));
        assertTrue(accepted.body().contains(STAFF_API_AUDIENCE));
        assertTrue(accepted.body().contains("ROLE_ADMINISTRATOR"));
        assertFalse(accepted.body().contains("ROLE_CUSTOMER"),
                "A staff-realm token carrying a customer role must not receive ROLE_CUSTOMER");

        HttpResponse<String> adminAccepted = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/security-e2e/admin"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, adminAccepted.statusCode(), adminAccepted.body());

        HttpResponse<String> customerDenied = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/security-e2e/customer"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, customerDenied.statusCode());

        HttpResponse<String> staffAdminQueue = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/admin/customers"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, staffAdminQueue.statusCode(),
                "A real ADMINISTRATOR token must access the business customer-administration endpoint");

        HttpResponse<String> staffDeniedCustomerOnboarding = backend.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + backendPort
                                + "/api/customers/me/onboarding"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, staffDeniedCustomerOnboarding.statusCode(),
                "A real ADMINISTRATOR token must be denied by the CUSTOMER-only business onboarding endpoint");
    }

    private String obtainAuthorizationCodePkceToken(
            String realm, String clientId, String redirectUri, String username, String password) throws Exception {
        CookieManager cookies = new LoopbackSecureCookieManager();
        HttpClient keycloak = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        byte[] verifierBytes = new byte[32];
        new SecureRandom().nextBytes(verifierBytes);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes);
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        String state = UUID.randomUUID().toString();
        String nonce = UUID.randomUUID().toString();

        String authorizationQuery = form("client_id", clientId)
                + "&" + form("redirect_uri", redirectUri)
                + "&" + form("response_type", "code")
                + "&" + form("scope", "openid profile email")
                + "&" + form("state", state)
                + "&" + form("nonce", nonce)
                + "&" + form("code_challenge", challenge)
                + "&" + form("code_challenge_method", "S256");
        URI authorizationUri = URI.create(keycloakBaseUrl() + "/realms/" + realm
                + "/protocol/openid-connect/auth?" + authorizationQuery);

        HttpResponse<String> loginPage = getFollowingRedirects(keycloak, authorizationUri);
        assertEquals(200, loginPage.statusCode(), loginPage.body());
        Matcher actionMatcher = Pattern.compile("action=[\"']([^\"']+)[\"']").matcher(loginPage.body());
        assertTrue(actionMatcher.find(), "Keycloak login form action must be present");

        URI action = authorizationUri.resolve(actionMatcher.group(1).replace("&amp;", "&"));
        String credentials = form("username", username) + "&" + form("password", password);
        HttpResponse<String> loginResponse = keycloak.send(
                HttpRequest.newBuilder(action)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(credentials))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertTrue(loginResponse.statusCode() == 302 || loginResponse.statusCode() == 303,
                "Keycloak must redirect after successful interactive login. "
                        + "authorizationUri=" + authorizationUri
                        + "; formAction=" + action
                        + "; cookies=" + cookies.getCookieStore().getCookies().stream()
                                .map(cookie -> cookie.getName() + "@" + cookie.getDomain()
                                        + cookie.getPath() + ";secure=" + cookie.getSecure())
                                .toList()
                        + "; response=" + loginResponse.body());
        String callbackLocation = loginResponse.headers().firstValue("Location")
                .orElseThrow(() -> new AssertionError("Keycloak did not return the authorization callback"));
        Map<String, String> callback = queryParameters(URI.create(callbackLocation));
        assertEquals(state, callback.get("state"), "OIDC state must round-trip");
        String code = callback.get("code");
        assertNotNull(code, "Authorization code must be returned");

        String tokenRequest = form("grant_type", "authorization_code")
                + "&" + form("client_id", clientId)
                + "&" + form("redirect_uri", redirectUri)
                + "&" + form("code", code)
                + "&" + form("code_verifier", verifier);
        HttpResponse<String> tokenResponse = keycloak.send(
                HttpRequest.newBuilder(URI.create(keycloakBaseUrl() + "/realms/" + realm
                                + "/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(tokenRequest))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertEquals(200, tokenResponse.statusCode(), tokenResponse.body());
        Matcher tokenMatcher = Pattern.compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"")
                .matcher(tokenResponse.body());
        assertTrue(tokenMatcher.find(), "Keycloak token response must contain an access token");
        return tokenMatcher.group(1);
    }

    /**
     * java.net.CookieManager does not implement the browser localhost exception for Secure cookies.
     * Browsers treat loopback origins as potentially trustworthy; for this local-only Keycloak test,
     * evaluate cookie matching as HTTPS only when the request host is localhost/127.0.0.1.
     * The Keycloak server, OIDC flow, PKCE validation and backend JWT verification remain unchanged.
     */
    private static final class LoopbackSecureCookieManager extends CookieManager {
        private LoopbackSecureCookieManager() {
            super(null, CookiePolicy.ACCEPT_ALL);
        }

        @Override
        public Map<String, List<String>> get(URI uri, Map<String, List<String>> requestHeaders)
                throws IOException {
            if ("http".equalsIgnoreCase(uri.getScheme())
                    && ("localhost".equalsIgnoreCase(uri.getHost())
                    || "127.0.0.1".equals(uri.getHost()))) {
                try {
                    URI loopbackSecureContext = new URI("https", uri.getUserInfo(), uri.getHost(),
                            uri.getPort(), uri.getPath(), uri.getQuery(), uri.getFragment());
                    return super.get(loopbackSecureContext, requestHeaders);
                } catch (URISyntaxException exception) {
                    throw new IOException("Unable to evaluate loopback cookies", exception);
                }
            }
            return super.get(uri, requestHeaders);
        }
    }

    private HttpResponse<String> getFollowingRedirects(HttpClient client, URI initial) throws Exception {
        URI current = initial;
        HttpResponse<String> response = null;
        for (int attempt = 0; attempt < 6; attempt++) {
            response = client.send(HttpRequest.newBuilder(current).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 300 || response.statusCode() >= 400) {
                return response;
            }
            String location = response.headers().firstValue("Location")
                    .orElseThrow(() -> new AssertionError("Keycloak redirect did not include Location"));
            current = current.resolve(location);
        }
        throw new AssertionError("Keycloak authorization flow exceeded redirect limit");
    }

    private static String form(String key, String value) {
        return URLEncoder.encode(key, StandardCharsets.UTF_8) + "="
                + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static Map<String, String> queryParameters(URI uri) {
        Map<String, String> values = new LinkedHashMap<>();
        String query = uri.getRawQuery();
        if (query == null) {
            return values;
        }
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = java.net.URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length == 1 ? "" : java.net.URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            values.put(key, value);
        }
        return values;
    }

    private static String keycloakBaseUrl() {
        return "http://" + KEYCLOAK.getHost() + ":" + KEYCLOAK.getMappedPort(8080);
    }

    private static String issuerUri() {
        return keycloakBaseUrl() + "/realms/" + REALM;
    }

    private static String jwkSetUri() {
        return issuerUri() + "/protocol/openid-connect/certs";
    }

    private static String staffIssuerUri() {
        return keycloakBaseUrl() + "/realms/" + STAFF_REALM;
    }

    private static String staffJwkSetUri() {
        return staffIssuerUri() + "/protocol/openid-connect/certs";
    }

    private static GenericContainer<?> createKeycloakContainer() {
        String customerRealm = realmImportWithEphemeralCustomer();
        String staffRealm = realmImportWithEphemeralAdministrator();
        return new GenericContainer<>(DockerImageName.parse("quay.io/keycloak/keycloak:26.8.3"))
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", BOOTSTRAP_ADMIN)
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", BOOTSTRAP_PASSWORD)
                .withEnv("KC_HEALTH_ENABLED", "true")
                .withEnv("KC_HTTP_ENABLED", "true")
                .withEnv("KC_HOSTNAME_STRICT", "false")
                .withNetwork(TEST_NETWORK)
                .withExposedPorts(8080, 9000)
                .withCopyToContainer(Transferable.of(customerRealm, 0444),
                        "/opt/keycloak/data/import/enterprise-order-platform-customers-realm.json")
                .withCopyToContainer(Transferable.of(staffRealm, 0444),
                        "/opt/keycloak/data/import/enterprise-order-platform-realm.json")
                .withCommand("start-dev", "--import-realm")
                .waitingFor(Wait.forHttp("/health/ready").forPort(9000).forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(3)));
    }

    private static String realmImportWithEphemeralCustomer() {
        try (InputStream input = KeycloakEndToEndIntegrationTest.class.getResourceAsStream(
                "/keycloak/enterprise-order-platform-realm.json")) {
            if (input == null) {
                throw new IllegalStateException("Keycloak test realm fixture is missing");
            }
            String base = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            base = base.replace("\"name\": \"CUSTOMER\"\n      }\n    ]",
                    "\"name\": \"CUSTOMER\"\n      },\n      {\n        \"name\": \"ADMINISTRATOR\"\n      }\n    ]");
            base = base.replace("\"CUSTOMER\"\n      ]",
                    "\"CUSTOMER\",\n        \"ADMINISTRATOR\"\n      ]");
            if (!base.contains("\"name\": \"ADMINISTRATOR\"")
                    || !base.contains("\"ADMINISTRATOR\"\n      ]")) {
                throw new IllegalStateException("Cross-realm customer test role could not be added to the isolated realm");
            }
            int closingBrace = base.lastIndexOf('}');
            if (closingBrace < 0) {
                throw new IllegalStateException("Keycloak test realm fixture is malformed");
            }
            String smtpServer = """
                    "smtpServer": {
                      "host": "mailpit",
                      "port": "1025",
                      "from": "no-reply@enterprise-order-platform.invalid",
                      "auth": "false",
                      "ssl": "false",
                      "starttls": "false"
                    }
                    """;
            String users = """
                    "users": [
                      {
                        "id": "%s",
                        "username": "%s",
                        "enabled": true,
                        "emailVerified": true,
                        "firstName": "Ephemeral",
                        "lastName": "Customer",
                        "email": "ephemeral-customer@example.invalid",
                        "credentials": [{
                          "type": "password",
                          "value": "%s",
                          "temporary": false
                        }],
                        "realmRoles": ["CUSTOMER", "ADMINISTRATOR"]
                      },
                      {
                        "id": "%s",
                        "username": "%s",
                        "enabled": true,
                        "emailVerified": false,
                        "firstName": "Unverified",
                        "lastName": "Customer",
                        "email": "unverified-customer@example.invalid",
                        "credentials": [{
                          "type": "password",
                          "value": "%s",
                          "temporary": false
                        }],
                        "realmRoles": ["CUSTOMER"]
                      }
                    ]
                    """.formatted(
                    TEST_USER_ID, TEST_USERNAME, TEST_PASSWORD,
                    UNVERIFIED_TEST_USER_ID, UNVERIFIED_TEST_USERNAME, UNVERIFIED_TEST_PASSWORD);
            return base.substring(0, closingBrace) + ",\n" + smtpServer + ",\n" + users + "\n}";
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static String realmImportWithEphemeralAdministrator() {
        try (InputStream input = KeycloakEndToEndIntegrationTest.class.getResourceAsStream(
                "/keycloak/enterprise-order-platform-staff-realm.json")) {
            if (input == null) {
                throw new IllegalStateException("Keycloak staff test realm fixture is missing");
            }
            String base = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            base = base.replace("{ \"name\": \"FULFILLMENT_OPERATOR\" }",
                    "{ \"name\": \"FULFILLMENT_OPERATOR\" }, { \"name\": \"CUSTOMER\" }");
            base = base.replace("\"FULFILLMENT_OPERATOR\"]",
                    "\"FULFILLMENT_OPERATOR\", \"CUSTOMER\"]");
            if (!base.contains("\"name\": \"CUSTOMER\"")
                    || !base.contains("\"FULFILLMENT_OPERATOR\", \"CUSTOMER\"")) {
                throw new IllegalStateException("Cross-realm staff test role could not be added to the isolated realm");
            }
            int closingBrace = base.lastIndexOf('}');
            if (closingBrace < 0) {
                throw new IllegalStateException("Keycloak staff test realm fixture is malformed");
            }
            String user = """
                    "users": [{
                      "id": "%s",
                      "username": "%s",
                      "enabled": true,
                      "emailVerified": true,
                      "firstName": "Ephemeral",
                      "lastName": "Administrator",
                      "email": "ephemeral-administrator@example.invalid",
                      "credentials": [{
                        "type": "password",
                        "value": "%s",
                        "temporary": false
                      }],
                      "realmRoles": ["ADMINISTRATOR", "CUSTOMER"]
                    }]
                    """.formatted(STAFF_TEST_USER_ID, STAFF_TEST_USERNAME, STAFF_TEST_PASSWORD);
            return base.substring(0, closingBrace) + ",\n" + user + "\n}";
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestEndpointConfiguration {
        @Bean
        SecurityE2eController securityE2eController() {
            return new SecurityE2eController();
        }
    }

    @RestController
    static class SecurityE2eController {
        @GetMapping("/api/security-e2e/principal")
        Map<String, Object> principal(@AuthenticationPrincipal Jwt jwt, Authentication authentication) {
            List<String> authorities = authentication.getAuthorities().stream()
                    .map(authority -> authority.getAuthority())
                    .sorted()
                    .toList();
            return Map.of(
                    "issuer", jwt.getIssuer().toString(),
                    "subject", jwt.getSubject(),
                    "audience", jwt.getAudience(),
                    "authorities", authorities
            );
        }

        @GetMapping("/api/security-e2e/customer")
        @PreAuthorize("hasRole('CUSTOMER')")
        String customerOnly() {
            return "customer";
        }

        @GetMapping("/api/security-e2e/admin")
        @PreAuthorize("hasRole('ADMINISTRATOR')")
        String administratorOnly() {
            return "administrator";
        }
    }
}
