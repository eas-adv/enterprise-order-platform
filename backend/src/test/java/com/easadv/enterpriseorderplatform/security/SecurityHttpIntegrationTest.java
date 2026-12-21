package com.easadv.enterpriseorderplatform.security;

import io.swagger.v3.oas.annotations.Hidden;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Set;
import java.util.Iterator;
import java.util.stream.Collectors;
import java.nio.file.Files;
import java.nio.file.Path;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK
)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(SecurityHttpIntegrationTest.TestControllerConfiguration.class)
class SecurityHttpIntegrationTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:4200";

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:19.0-alpine3.25")
                    .withDatabaseName("enterprise_order_platform")
                    .withUsername("eop_test")
                    .withPassword("eop_test_password");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    private String configuredIssuer;

    @Test
    void healthEndpointMustBePublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void apiMustRejectRequestsWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/security-test/authenticated"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void apiMustAcceptAuthenticatedRequests() throws Exception {
        MvcResult result = mockMvc.perform(
                        get("/api/security-test/authenticated")
                                .with(jwt())
                )
                .andExpect(status().isOk())
                .andReturn();

        assertNull(
                result.getRequest().getSession(false),
                "Stateless API must not create an HTTP session"
        );
    }

    @Test
    void administratorEndpointMustAcceptAdministratorRole() throws Exception {
        mockMvc.perform(
                        get("/api/security-test/admin")
                                .with(jwt().authorities(
                                        new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")
                                ))
                )
                .andExpect(status().isOk());
    }

    @Test
    void administratorEndpointMustRejectCustomerRole() throws Exception {
        mockMvc.perform(
                        get("/api/security-test/admin")
                                .with(jwt().authorities(
                                        new SimpleGrantedAuthority("ROLE_CUSTOMER")
                                ))
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void processingStartMustRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/start"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void processingStartMustRejectCustomerRole() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/start")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void processingStartMustAllowFulfillmentOperatorRole() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/start")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("processing-test-operator"))
                                .authorities(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void processingStartMustAllowAdministratorRole() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/start")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("processing-test-administrator"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void completionEvidenceMustRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void completionEvidenceMustRequireCustomerMappingForCustomerRole() throws Exception {
        mockMvc.perform(get("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("unmapped-completion-customer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void completionEvidenceMustAllowFulfillmentOperatorRole() throws Exception {
        mockMvc.perform(get("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("processing-completion-read-operator"))
                                .authorities(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void completionEvidenceMustAllowAdministratorRole() throws Exception {
        mockMvc.perform(get("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("processing-completion-read-administrator"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void processingCompletionMustRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void processingCompletionMustRejectCustomerRole() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void processingCompletionMustAllowFulfillmentOperatorRole() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("processing-completion-test-operator"))
                                .authorities(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void processingCompletionMustRejectProofReferenceLongerThan512Characters() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion")
                        .contentType("application/json")
                        .content("{\"proofReference\":\"" + "x".repeat(513) + "\"}")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("processing-completion-test-validation"))
                                .authorities(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void processingCompletionMustAllowAdministratorRole() throws Exception {
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("processing-completion-test-administrator"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void inventoryOperatorMustNotCrossIntoFulfillmentOrdersOrAdministrativeMutations() throws Exception {
        var inventoryOperator = jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                .subject("inventory-role-matrix"))
                .authorities(new SimpleGrantedAuthority("ROLE_INVENTORY_OPERATOR"));
        String productBody = """
                {"sku":"role-matrix-product","description":"Role matrix product","price":"1.00"}
                """;
        String customerBody = """
                {"identitySubject":"role-matrix-customer","profile":{"type":"INDIVIDUAL",
                "fullName":"Role Matrix Customer","taxIdentifier":"52998224725",
                "email":"role-matrix@example.com","phone":"11999999999"}}
                """;
        String orderBody = """
                {"fulfillmentMethod":"CUSTOMER_COLLECTION","lines":[
                {"productId":"00000000-0000-0000-0000-000000000001","quantity":1}]}
                """;

        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/start")
                        .with(inventoryOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/processing/orders/00000000-0000-0000-0000-000000000001/completion")
                        .contentType("application/json").content("{}").with(inventoryOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/orders").header("Idempotency-Key", "inventory-role-matrix")
                        .contentType("application/json").content(orderBody).with(inventoryOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/orders").with(inventoryOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/orders/00000000-0000-0000-0000-000000000001/cancellation")
                        .contentType("application/json").content("{\"reason\":\"DUPLICATE_ORDER\"}")
                        .with(inventoryOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/customers").contentType("application/json")
                        .content(customerBody).with(inventoryOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/customers/00000000-0000-0000-0000-000000000001/status")
                        .contentType("application/json").content("{\"status\":\"SUSPENDED\"}")
                        .with(inventoryOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/products").contentType("application/json")
                        .content(productBody).with(inventoryOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/products/00000000-0000-0000-0000-000000000001")
                        .contentType("application/json").content(productBody).with(inventoryOperator))
                .andExpect(status().isForbidden());
    }

    @Test
    void fulfillmentOperatorMustNotMutateInventoryCatalogOrCustomerAdministration() throws Exception {
        var fulfillmentOperator = jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                .subject("fulfillment-role-matrix"))
                .authorities(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"));
        String productBody = """
                {"sku":"fulfillment-role-product","description":"Fulfillment role product","price":"1.00"}
                """;
        String customerBody = """
                {"identitySubject":"fulfillment-role-customer","profile":{"type":"INDIVIDUAL",
                "fullName":"Fulfillment Role Customer","taxIdentifier":"52998224725",
                "email":"fulfillment-role@example.com","phone":"11999999999"}}
                """;
        String orderBody = """
                {"fulfillmentMethod":"CUSTOMER_COLLECTION","lines":[
                {"productId":"00000000-0000-0000-0000-000000000001","quantity":1}]}
                """;

        mockMvc.perform(post("/api/inventory/products/00000000-0000-0000-0000-000000000001/opening-balance")
                        .contentType("application/json").content("{\"quantity\":1,\"note\":\"role matrix\"}")
                        .with(fulfillmentOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/inventory/products/00000000-0000-0000-0000-000000000001/adjustments")
                        .contentType("application/json")
                        .content("{\"delta\":1,\"reasonCode\":\"RECEIPT\",\"note\":\"role matrix\"}")
                        .with(fulfillmentOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/products").contentType("application/json")
                        .content(productBody).with(fulfillmentOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/products/00000000-0000-0000-0000-000000000001/status")
                        .contentType("application/json").content("{\"status\":\"INACTIVE\"}")
                        .with(fulfillmentOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/customers").contentType("application/json")
                        .content(customerBody).with(fulfillmentOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/orders").header("Idempotency-Key", "fulfillment-role-matrix")
                        .contentType("application/json").content(orderBody).with(fulfillmentOperator))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/customers/00000000-0000-0000-0000-000000000001/status")
                        .contentType("application/json").content("{\"status\":\"SUSPENDED\"}")
                        .with(fulfillmentOperator))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerMustNotPerformInventoryOrAdministrativeMutations() throws Exception {
        var customer = jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                .subject("customer-role-matrix"))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
        String productBody = """
                {"sku":"customer-role-product","description":"Customer role product","price":"1.00"}
                """;
        String customerBody = """
                {"identitySubject":"blocked-role-customer","profile":{"type":"INDIVIDUAL",
                "fullName":"Blocked Role Customer","taxIdentifier":"52998224725",
                "email":"blocked-role@example.com","phone":"11999999999"}}
                """;

        mockMvc.perform(post("/api/inventory/products/00000000-0000-0000-0000-000000000001/opening-balance")
                        .contentType("application/json").content("{\"quantity\":1,\"note\":\"role matrix\"}")
                        .with(customer))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/inventory/products/00000000-0000-0000-0000-000000000001/adjustments")
                        .contentType("application/json")
                        .content("{\"delta\":1,\"reasonCode\":\"RECEIPT\",\"note\":\"role matrix\"}")
                        .with(customer))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/products").contentType("application/json")
                        .content(productBody).with(customer))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/customers").contentType("application/json")
                        .content(customerBody).with(customer))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/customers/00000000-0000-0000-0000-000000000001/status")
                        .contentType("application/json").content("{\"status\":\"SUSPENDED\"}")
                        .with(customer))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyCustomerFulfillmentOperatorOrAdministratorMayEnterOrderCancellation() throws Exception {
        String orderId = "00000000-0000-0000-0000-000000000001";
        String requestBody = "{\"reason\":\"DUPLICATE_ORDER\"}";
        mockMvc.perform(post("/api/orders/{id}/cancellation", orderId)
                        .contentType("application/json").content(requestBody)
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("fulfillment-cancel-role"))
                                .authorities(new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/orders/{id}/cancellation", orderId)
                        .contentType("application/json").content(requestBody)
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("admin-cancel-role"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/orders/{id}/cancellation", orderId)
                        .contentType("application/json").content("{\"reason\":\"CUSTOMER_REQUEST\"}")
                        .with(jwt().jwt(token -> token.issuer("https://issuer.example/realm")
                                .subject("unmapped-cancel-customer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorMayReachAdministrativeAndInventoryOperations() throws Exception {
        var administrator = jwt().jwt(token -> token
                .issuer(configuredIssuer)
                .subject("administrator-role-matrix"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"));
        mockMvc.perform(patch("/api/customers/00000000-0000-0000-0000-000000000001/status")
                        .contentType("application/json").content("{\"status\":\"SUSPENDED\"}")
                        .with(administrator))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/inventory/products/00000000-0000-0000-0000-000000000001/opening-balance")
                        .contentType("application/json").content("{\"quantity\":1,\"note\":\"role matrix\"}")
                        .with(administrator))
                .andExpect(status().isNotFound());
    }

    @Test
    void corsMustAllowConfiguredAngularOrigin() throws Exception {
        MockHttpServletRequestBuilder request = options(
                        "/api/security-test/authenticated"
                )
                .header("Origin", ALLOWED_ORIGIN)
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "Authorization");

        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Access-Control-Allow-Origin",
                        ALLOWED_ORIGIN
                ));
    }

    @Test
    void corsMustAllowIdempotencyKeyHeaderForOrderPlacement() throws Exception {
        mockMvc.perform(options("/api/orders")
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type,Idempotency-Key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Idempotency-Key")));
    }

    @Test
    void corsMustRejectUnconfiguredOrigin() throws Exception {
        MockHttpServletRequestBuilder request = options(
                        "/api/security-test/authenticated"
                )
                .header("Origin", "https://unauthorized.example")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "Authorization");

        mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }


    @Test
    void openApiDocumentMustExposeTheCompleteFrontendContractAndExportJson() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")
                        )))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/json")))
                .andReturn();

        String document = result.getResponse().getContentAsString();
        JsonNode root = new ObjectMapper().readTree(document);
        JsonNode paths = root.path("paths");

        Set<String> expectedPaths = Set.of(
                "/api/customers",
                "/api/customers/me",
                "/api/customers/{customerId}/status",
                "/api/admin/customers",
                "/api/admin/customers/{customerId}",
                "/api/admin/customers/{customerId}/approval",
                "/api/admin/customers/{customerId}/rejection",
                "/api/admin/customers/{customerId}/suspension",
                "/api/admin/customers/{customerId}/reactivation",
                "/api/admin/customers/{customerId}/decisions",
                "/api/products",
                "/api/products/{productId}",
                "/api/products/{productId}/status",
                "/api/inventory/products",
                "/api/inventory/products/{productId}",
                "/api/inventory/products/{productId}/opening-balance",
                "/api/inventory/products/{productId}/adjustments",
                "/api/orders",
                "/api/orders/{orderId}",
                "/api/orders/{orderId}/cancellation",
                "/api/processing/orders/{orderId}/start",
                "/api/processing/orders/{orderId}/completion"
        );
        Set<String> actualPaths = paths.fieldNames().hasNext()
                ? java.util.stream.StreamSupport.stream(
                        java.util.Spliterators.spliteratorUnknownSize(
                                paths.fieldNames(), java.util.Spliterator.ORDERED),
                        false).collect(Collectors.toSet())
                : Set.of();

        assertEquals(expectedPaths, actualPaths, "OpenAPI paths must match the reviewed 22-route inventory");

        Set<String> httpMethods = Set.of("get", "post", "put", "patch", "delete", "options", "head", "trace");
        int operationCount = 0;
        Iterator<JsonNode> pathItems = paths.elements();
        while (pathItems.hasNext()) {
            JsonNode pathItem = pathItems.next();
            for (String method : httpMethods) {
                if (pathItem.has(method)) {
                    operationCount++;
                }
            }
        }
        assertEquals(27, operationCount, "OpenAPI must expose all 27 reviewed business operations");
        assertEquals("bearer", root.path("components").path("securitySchemes")
                .path("bearerAuth").path("scheme").asText());

        JsonNode orderCreate = paths.path("/api/orders").path("post");
        assertEquals(true, orderCreate.path("responses").has("201"));
        assertEquals(false, orderCreate.path("responses").has("200"));
        assertEquals("#/components/schemas/OrderCreatedView",
                orderCreate.path("responses").path("201").path("content")
                        .path("application/json").path("schema").path("$ref").asText());
        JsonNode schemas = root.path("components").path("schemas");
        assertEquals(true, schemas.has("OrderCreatedView"));
        assertEquals(true, schemas.has("OrderAddressView"));
        assertEquals(true, schemas.has("OrderLineView"));
        assertEquals("object", schemas.path("OrderCreatedView").path("type").asText());
        assertEquals("object", schemas.path("OrderAddressView").path("type").asText());
        assertEquals("object", schemas.path("OrderLineView").path("type").asText());
        assertEquals("string", schemas.path("ProblemDetail").path("properties").path("title").path("type").asText());
        assertEquals("integer", schemas.path("ProblemDetail").path("properties").path("status").path("type").asText());
        assertEquals("string", schemas.path("ProblemDetail").path("properties").path("code").path("type").asText());
        assertAllSchemaReferencesResolve(root, schemas);
        assertEquals(false, orderCreate.path("responses").path("401").has("content"));
        assertEquals(false, paths.path("/api/products").path("get").path("responses").has("409"),
                "Read-only catalog listing must not advertise business conflicts");
        assertEquals(false, paths.path("/api/orders").path("get").path("responses").has("409"),
                "Read-only order listing must not advertise business conflicts");
        assertEquals(true, paths.path("/api/products/{productId}").path("get").path("responses").has("404"));
        assertEquals(false, paths.path("/api/products").path("get").path("responses").has("404"));
        assertEquals(true, root.findParents("*/*").isEmpty());

        assertEquals(true, paths.path("/api/orders/{orderId}/cancellation")
                .path("post").path("responses").has("204"));
        assertEquals(false, paths.path("/api/orders/{orderId}/cancellation")
                .path("post").path("responses").has("200"));
        assertEquals(true, paths.path("/api/processing/orders/{orderId}/start")
                .path("post").path("responses").has("204"));
        assertEquals(true, paths.path("/api/processing/orders/{orderId}/completion")
                .path("post").path("responses").has("204"));

        JsonNode listProducts = paths.path("/api/products").path("get");
        JsonNode pageParameter = findParameter(listProducts, "page");
        JsonNode sizeParameter = findParameter(listProducts, "size");
        assertEquals(0, pageParameter.path("schema").path("minimum").asInt());
        assertEquals(1, sizeParameter.path("schema").path("minimum").asInt());
        assertEquals(100, sizeParameter.path("schema").path("maximum").asInt());
        assertEquals(true, findParameter(listProducts, "sortBy").path("schema")
                .path("enum").toString().contains("updatedAt"));
        assertEquals(true, findParameter(listProducts, "status").path("schema")
                .path("enum").toString().contains("ALL"));
        JsonNode inventoryList = paths.path("/api/inventory/products").path("get");
        assertEquals(100, findParameter(inventoryList, "size").path("schema").path("maximum").asInt());

        JsonNode orderList = paths.path("/api/orders").path("get");
        assertEquals(true, findParameter(orderList, "sort").path("schema")
                .path("enum").toString().contains("createdAt"));
        assertEquals(true, findParameter(orderList, "direction").path("schema")
                .path("enum").toString().contains("desc"));

        JsonNode orderHeader = findParameter(orderCreate, "Idempotency-Key");
        assertEquals(true, orderHeader.path("required").asBoolean());
        assertEquals(1, orderHeader.path("schema").path("minLength").asInt());
        assertEquals(128, orderHeader.path("schema").path("maxLength").asInt());
        assertEquals("[\\x20-\\x7E]{1,128}",
                orderHeader.path("schema").path("pattern").asText());

        JsonNode adjustmentSchema = root.path("components").path("schemas").path("StockAdjustmentRequest");
        assertEquals(true, adjustmentSchema.path("required").toString().contains("delta"));
        assertEquals(true, adjustmentSchema.path("required").toString().contains("reasonCode"));
        assertEquals(500, root.path("components").path("schemas").path("OpeningBalanceRequest")
                .path("properties").path("note").path("maxLength").asInt());
        assertEquals(true, orderCreate.path("responses").path("400").path("content")
                .has("application/problem+json"));
        assertEquals(true, root.path("components").path("schemas").has("ProblemDetail"));
        assertEquals(false, root.path("servers").elements().hasNext());

        Path export = Path.of("target", "openapi-generated.json");
        Files.createDirectories(export.getParent());
        Files.writeString(export, document);
    }

    @Test
    void openApiDocumentMustRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void openApiDocumentMustRejectNonAdministratorRoles() throws Exception {
        mockMvc.perform(get("/v3/api-docs")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority("ROLE_CUSTOMER")
                        )))
                .andExpect(status().isForbidden());
    }

    @Test
    void openApiDocumentMustBeAvailableToAdministrators() throws Exception {
        mockMvc.perform(get("/v3/api-docs")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")
                        )))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/json")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("/api/orders")));
    }

    private void assertAllSchemaReferencesResolve(JsonNode node, JsonNode schemas) {
        if (node.isObject()) {
            JsonNode reference = node.get("$ref");
            if (reference != null) {
                String value = reference.asText();
                String prefix = "#/components/schemas/";
                if (value.startsWith(prefix)) {
                    String schemaName = value.substring(prefix.length());
                    if (!schemas.has(schemaName)) {
                        throw new AssertionError("Unresolved OpenAPI schema reference: " + value);
                    }
                }
            }
            node.fields().forEachRemaining(entry ->
                    assertAllSchemaReferencesResolve(entry.getValue(), schemas));
        } else if (node.isArray()) {
            node.forEach(child -> assertAllSchemaReferencesResolve(child, schemas));
        }
    }

    private JsonNode findParameter(JsonNode operation, String name) {
        for (JsonNode parameter : operation.path("parameters")) {
            if (name.equals(parameter.path("name").asText())) return parameter;
        }
        throw new AssertionError("OpenAPI parameter not found: " + name);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestControllerConfiguration {

        @Bean
        TestSecurityController testSecurityController() {
            return new TestSecurityController();
        }
    }

    @Hidden
    @RestController
    static class TestSecurityController {

        @GetMapping("/api/security-test/authenticated")
        String authenticated() {
            return "authenticated";
        }

        @GetMapping("/api/security-test/admin")
        @PreAuthorize("hasRole('ADMINISTRATOR')")
        String administrator() {
            return "administrator";
        }
    }
}
