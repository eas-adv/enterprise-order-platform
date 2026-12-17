package com.easadv.enterpriseorderplatform.config;

import com.easadv.enterpriseorderplatform.orders.application.OrderCreatedView;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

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
                                .bearerFormat("JWT")));
    }

    @Bean
    OpenApiCustomizer frontendContractCustomizer() {
        return openApi -> {
            // A fixed server URL is deliberately omitted: the API port and host are environment-configurable.
            openApi.setServers(null);

            Map<String, Schema> orderSchemas = ModelConverters.getInstance()
                    .read(OrderCreatedView.class);
            orderSchemas.forEach((name, schema) -> openApi.getComponents().addSchemas(name, schema));

            Schema<?> problemSchema = new Schema<>()
                    .type("object")
                    .description("RFC 9457 Problem Details. The code extension is present on controller-advice responses; fields may be absent on authentication-filter responses.")
                    .addProperties("type", new Schema<>().type("string").format("uri-reference"))
                    .addProperties("title", new Schema<>().type("string"))
                    .addProperties("status", new Schema<>().type("integer").format("int32"))
                    .addProperties("detail", new Schema<>().type("string"))
                    .addProperties("instance", new Schema<>().type("string").format("uri-reference"))
                    .addProperties("code", new Schema<>().type("string"));
            openApi.getComponents().addSchemas("ProblemDetail", problemSchema);

            for (Map.Entry<String, PathItem> pathEntry : openApi.getPaths().entrySet()) {
                String path = pathEntry.getKey();
                PathItem pathItem = pathEntry.getValue();
                for (Operation operation : pathItem.readOperations()) {
                    normalizeJsonResponses(operation);
                    operation.getResponses().addApiResponse("default", new ApiResponse()
                            .description("Error response. Controller validation and business errors use RFC 9457 Problem Details; authentication-filter responses may omit some fields.")
                            .content(new Content().addMediaType("application/problem+json",
                                    new MediaType().schema(new Schema<>().$ref("#/components/schemas/ProblemDetail")))));
                }

                if ("/api/orders".equals(path) && pathItem.getPost() != null) {
                    Operation operation = pathItem.getPost();
                    operation.getResponses().remove("200");
                    operation.getResponses().addApiResponse("201", new ApiResponse()
                            .description("Order created, or the original representation replayed for an identical idempotent retry.")
                            .content(new Content().addMediaType("application/json",
                                    new MediaType().schema(new Schema<>().$ref("#/components/schemas/OrderCreatedView")))));
                }

                if ("/api/orders/{orderId}/cancellation".equals(path) && pathItem.getPost() != null) {
                    pathItem.getPost().getResponses().remove("200");
                    pathItem.getPost().getResponses().addApiResponse("204",
                            new ApiResponse().description("Order cancelled. No response body."));
                }

                if ("/api/processing/orders/{orderId}/start".equals(path) && pathItem.getPost() != null) {
                    pathItem.getPost().getResponses().remove("200");
                    pathItem.getPost().getResponses().addApiResponse("204",
                            new ApiResponse().description("Processing started. No response body."));
                }

                if ("/api/processing/orders/{orderId}/completion".equals(path) && pathItem.getPost() != null) {
                    pathItem.getPost().getResponses().remove("200");
                    pathItem.getPost().getResponses().addApiResponse("204",
                            new ApiResponse().description("Fulfillment completed. No response body."));
                }
            }
        };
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
