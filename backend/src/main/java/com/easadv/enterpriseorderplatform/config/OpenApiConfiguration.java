package com.easadv.enterpriseorderplatform.config;

import com.easadv.enterpriseorderplatform.orders.application.OrderCreatedView;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Configuration
public class OpenApiConfiguration {

    @Bean
    OpenAPI enterpriseOrderPlatformOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Enterprise Order Platform API")
                        .version("1.0.0")
                        .description("""
                                REST API contract generated from the running Spring MVC implementation.
                                Business endpoints require a bearer JWT. Role and ownership rules are
                                enforced by the backend and remain authoritative. Error responses use
                                RFC 9457 Problem Details where produced by the API; authentication-filter
                                responses may have a reduced body.
                                """))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT"))
                        .addSecuritySchemes("bffSessionCookie", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("__Host-eop_bff_session")));
    }

    @Bean
    OpenApiCustomizer frontendContractCustomizer() {
        return openApi -> {
            // The API origin is environment-configurable; do not publish a misleading fixed server.
            openApi.setServers(List.of());

            // readAll registers the root DTO and every transitively referenced DTO.
            Map<String, Schema> orderSchemas = ModelConverters.getInstance()
                    .readAll(OrderCreatedView.class);
            orderSchemas.forEach(openApi.getComponents()::addSchemas);

            // swagger-core may omit the explicit type on record schemas when the resolved
            // model has no inline properties (for example, when it is represented by a ref).
            // These three response DTOs are object contracts; declare that explicitly without
            // replacing their generated properties or nested references.
            for (String schemaName : Set.of("OrderCreatedView", "OrderAddressView", "OrderLineView")) {
                Schema<?> schema = openApi.getComponents().getSchemas().get(schemaName);
                if (schema == null) {
                    throw new IllegalStateException("Missing generated OpenAPI schema: " + schemaName);
                }
                schema.setTypes(Set.of("object"));
            }

            Schema<?> problemSchema = new Schema<>()
                    .types(Set.of("object"))
                    .description("RFC 9457 Problem Details. The code extension is present on controller-advice responses; fields may be absent on authentication-filter responses.")
                    .addProperties("type", new StringSchema().format("uri-reference"))
                    .addProperties("title", new StringSchema())
                    .addProperties("status", new IntegerSchema().format("int32"))
                    .addProperties("detail", new StringSchema())
                    .addProperties("instance", new StringSchema().format("uri-reference"))
                    .addProperties("code", new StringSchema());
            openApi.getComponents().addSchemas("ProblemDetail", problemSchema);
            enrichRequestSchemas(openApi);

            for (Map.Entry<String, PathItem> pathEntry : openApi.getPaths().entrySet()) {
                String path = pathEntry.getKey();
                for (Map.Entry<PathItem.HttpMethod, Operation> operationEntry
                        : pathEntry.getValue().readOperationsMap().entrySet()) {
                    Operation operation = operationEntry.getValue();
                    normalizeJsonResponses(operation);
                    applyParameterConstraints(path, operation);
                    addApplicableErrorResponses(path, operationEntry.getKey(), operation);
                }
            }

            PathItem orders = openApi.getPaths().get("/api/orders");
            if (orders != null && orders.getPost() != null) {
                Operation operation = orders.getPost();
                operation.getResponses().remove("200");
                operation.getResponses().addApiResponse("201", new ApiResponse()
                        .description("Order created, or the original representation replayed for an identical idempotent retry.")
                        .content(new Content().addMediaType("application/json",
                                new MediaType().schema(new Schema<>().$ref("#/components/schemas/OrderCreatedView")))));
            }

            addNoContentSuccess(openApi, "/api/orders/{orderId}/cancellation",
                    "Order cancelled. No response body.");
            addNoContentSuccess(openApi, "/api/processing/orders/{orderId}/start",
                    "Processing started. No response body.");
            addNoContentSuccess(openApi, "/api/processing/orders/{orderId}/completion",
                    "Fulfillment completed. No response body.");
        };
    }

    private void addApplicableErrorResponses(String path, PathItem.HttpMethod method, Operation operation) {
        Content problemContent = new Content().addMediaType("application/problem+json",
                new MediaType().schema(new Schema<>().$ref("#/components/schemas/ProblemDetail")));

        // Authentication and authorization are enforced for every business operation.
        operation.getResponses().addApiResponse("401", new ApiResponse()
                .description("Missing or invalid bearer token. The security filter chain does not guarantee a Problem Details body."));
        operation.getResponses().addApiResponse("403", new ApiResponse()
                .description("Authenticated principal is not authorized. The security filter chain does not guarantee a Problem Details body."));

        // Collection reads validate pagination; writes validate request bodies and path identifiers.
        operation.getResponses().addApiResponse("400", new ApiResponse()
                .description("Malformed, invalid or unsupported request parameters or body, where applicable.")
                .content(problemContent));

        if (path.contains("{") || path.endsWith("/me")) {
            operation.getResponses().addApiResponse("404", new ApiResponse()
                    .description("Requested resource is absent or intentionally hidden by ownership policy.")
                    .content(problemContent));
        }

        // Conflict responses are limited to state-changing operations; read operations do not
        // advertise business conflicts that their handlers do not produce.
        if (method == PathItem.HttpMethod.POST
                || method == PathItem.HttpMethod.PUT
                || method == PathItem.HttpMethod.PATCH) {
            operation.getResponses().addApiResponse("409", new ApiResponse()
                    .description("Business, lifecycle, inventory or idempotency conflict.")
                    .content(problemContent));
        }
    }

    private void addNoContentSuccess(OpenAPI openApi, String path, String description) {
        PathItem item = openApi.getPaths().get(path);
        if (item == null || item.getPost() == null) return;
        item.getPost().getResponses().remove("200");
        item.getPost().getResponses().addApiResponse("204",
                new ApiResponse().description(description));
    }

    private void enrichRequestSchemas(OpenAPI openApi) {
        Schema<?> adjustment = openApi.getComponents().getSchemas().get("StockAdjustmentRequest");
        if (adjustment != null) {
            adjustment.setRequired(List.of("delta", "reasonCode"));
            if (adjustment.getProperties() != null && adjustment.getProperties().get("delta") instanceof Schema<?> delta) {
                delta.setDescription("Non-zero stock delta. Positive for RECEIPT and FOUND_STOCK; negative for DAMAGE and LOSS; either sign for COUNT_CORRECTION.");
            }
        }

        Schema<?> opening = openApi.getComponents().getSchemas().get("OpeningBalanceRequest");
        if (opening != null && opening.getProperties() != null
                && opening.getProperties().get("note") instanceof Schema<?> note) {
            note.setMaxLength(500);
        }

        Schema<?> placeOrder = openApi.getComponents().getSchemas().get("PlaceOrderRequest");
        if (placeOrder != null && placeOrder.getProperties() != null
                && placeOrder.getProperties().get("deliveryAddress") instanceof Schema<?> address) {
            address.setDescription("Required and complete only when fulfillmentMethod is DIRECT_DELIVERY. Not used for CUSTOMER_COLLECTION. State and country must be two-character codes.");
        }
    }

    private void applyParameterConstraints(String path, Operation operation) {
        if (operation.getParameters() == null) return;
        for (Parameter parameter : operation.getParameters()) {
            if (!"query".equals(parameter.getIn()) || parameter.getSchema() == null) {
                if ("Idempotency-Key".equals(parameter.getName()) && parameter.getSchema() != null) {
                    parameter.setRequired(true);
                    parameter.setDescription("Required for every logical order submission. Reuse only for an identical retry; create a new key for a new or changed order.");
                    parameter.getSchema().setMinLength(1);
                    parameter.getSchema().setMaxLength(128);
                    parameter.getSchema().setPattern("[\\x20-\\x7E]{1,128}");
                }
                continue;
            }

            Schema schema = parameter.getSchema();
            switch (parameter.getName()) {
                case "page" -> {
                    schema.setMinimum(BigDecimal.ZERO);
                    parameter.setDescription("Zero-based page index.");
                }
                case "size" -> {
                    schema.setMinimum(BigDecimal.ONE);
                    schema.setMaximum(BigDecimal.valueOf(100));
                    parameter.setDescription("Page size; minimum 1, maximum 100.");
                }
                case "sortBy" -> {
                    schema.setEnum(List.of("id", "sku", "description", "price", "status", "createdAt", "updatedAt"));
                    parameter.setDescription("Allowed product sort field.");
                }
                case "sort" -> {
                    schema.setEnum(List.of("createdAt", "total", "status"));
                    parameter.setDescription("Allowed order sort field.");
                }
                case "direction" -> {
                    schema.setEnum(path.equals("/api/orders")
                            ? List.of("asc", "desc") : List.of("ASC", "DESC"));
                    parameter.setDescription("Sort direction.");
                }
                case "status" -> {
                    schema.setEnum(List.of("ACTIVE", "INACTIVE", "ALL"));
                    parameter.setDescription("Product status filter. INACTIVE and ALL require ADMINISTRATOR.");
                }
                default -> { }
            }
        }
    }

    private void normalizeJsonResponses(Operation operation) {
        if (operation.getResponses() == null) return;
        operation.getResponses().values().forEach(response -> {
            if (response.getContent() == null) return;
            var wildcard = response.getContent().get("*/*");
            if (wildcard != null) {
                response.getContent().remove("*/*");
                response.getContent().addMediaType("application/json", wildcard);
            }
        });
    }
}
