package com.uit.se.doan2.edumate.config;

import java.io.InputStream;

import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.OpenAPI;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Supplements generated controller documentation with the closed W10 wire contract. */
@Configuration
public class W10OpenApiConfiguration {
  private static final String EXPLANATION =
      "/api/v1/plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/explanation";
  private static final String REVISION = "/api/v1/plans/{planId}/revisions/{revisionId}";

  @Bean
  OpenApiCustomizer w10OpenApiCustomizer() {
    return api -> {
      try (InputStream input = getClass().getResourceAsStream("/openapi/w10.json")) {
        if (input == null) {
          throw new IllegalStateException("Missing W10 OpenAPI contract");
        }
        OpenAPI contract = Json.mapper().readValue(input, OpenAPI.class);
        contract.getComponents().getSchemas().forEach(api.getComponents()::addSchemas);
        contract
            .getComponents()
            .getSecuritySchemes()
            .forEach(api.getComponents()::addSecuritySchemes);
        api.getPaths().get(EXPLANATION).setGet(contract.getPaths().get(EXPLANATION).getGet());
        api.getPaths()
            .get(REVISION)
            .getGet()
            .getResponses()
            .put("200", contract.getPaths().get(REVISION).getGet().getResponses().get("200"));
      } catch (Exception exception) {
        throw new IllegalStateException("Cannot apply W10 OpenAPI contract", exception);
      }
    };
  }
}
