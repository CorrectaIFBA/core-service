package io.correcta.core.config

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springdoc.core.models.GroupedOpenApi
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * OpenAPI document with the `bearerAuth` JWT scheme applied to every operation.
 *
 * Swagger UI shows one group per module, so each module keeps its own API page.
 */
@Configuration
class OpenApiConfig {

  @Bean
  fun customOpenAPI(): OpenAPI = OpenAPI()
    .addSecurityItem(SecurityRequirement().addList("bearerAuth"))
    .components(
      Components()
        .addSecuritySchemes(
          "bearerAuth",
          SecurityScheme()
            .type(SecurityScheme.Type.HTTP)
            .scheme("bearer")
            .bearerFormat("JWT"),
        ),
    )

  @Bean
  fun identityApi(): GroupedOpenApi = moduleApi("identity", "io.correcta.identities")

  @Bean
  fun cohortApi(): GroupedOpenApi = moduleApi("cohort", "io.correcta.cohort")

  @Bean
  fun assessmentApi(): GroupedOpenApi = moduleApi("assessment", "io.correcta.assessment")

  @Bean
  fun workspaceApi(): GroupedOpenApi = moduleApi("workspace", "io.correcta.workspace")

  @Bean
  fun evaluationApi(): GroupedOpenApi = moduleApi("evaluation", "io.correcta.evaluation")

  private fun moduleApi(group: String, basePackage: String): GroupedOpenApi = GroupedOpenApi.builder()
    .group(group)
    .packagesToScan(basePackage)
    .build()
}