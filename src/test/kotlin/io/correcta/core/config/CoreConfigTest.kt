package io.correcta.core.config

import io.swagger.v3.oas.models.security.SecurityScheme
import org.junit.jupiter.api.Test
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter
import java.time.Clock
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CoreConfigTest {

  @Test
  fun `open api declares the bearer security scheme`() {
    val openApi = OpenApiConfig().customOpenAPI()

    assertEquals(SecurityScheme.Type.HTTP, openApi.components.securitySchemes.getValue("bearerAuth").type)
    assertEquals("bearer", openApi.components.securitySchemes.getValue("bearerAuth").scheme)
    assertEquals("JWT", openApi.components.securitySchemes.getValue("bearerAuth").bearerFormat)
    assertTrue(openApi.security.single().containsKey("bearerAuth"))
  }

  @Test
  fun `open api has one group per module`() {
    val config = OpenApiConfig()
    val groups = listOf(config.identityApi(), config.cohortApi(), config.assessmentApi(), config.workspaceApi(), config.evaluationApi())

    assertEquals(listOf("identity", "cohort", "assessment", "workspace", "evaluation"), groups.map { it.group })
    assertEquals(listOf("io.correcta.identities"), groups.first().packagesToScan)
  }

  @Test
  fun `rabbit messages are json`() {
    assertIs<Jackson2JsonMessageConverter>(RabbitConfig().rabbitMessageConverter())
  }

  @Test
  fun `clock is utc`() {
    assertEquals(Clock.systemUTC().zone, SchedulingConfig().clock().zone)
    assertEquals(ZoneOffset.UTC, SchedulingConfig().clock().zone)
  }
}