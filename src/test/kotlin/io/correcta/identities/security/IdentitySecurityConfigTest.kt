package io.correcta.identities.security

import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IdentitySecurityConfigTest {

  @Test
  fun `cors allows the trusted origins with credentials`() {
    val config = IdentitySecurityConfig(mockk(), mockk(), mockk(), mockk(), listOf("https://correcta.live"))

    val source = config.corsConfigurationSource() as UrlBasedCorsConfigurationSource
    val cors = source.getCorsConfiguration(MockHttpServletRequest("GET", "/any"))!!

    assertEquals(listOf("https://correcta.live"), cors.allowedOriginPatterns)
    assertEquals(listOf("*"), cors.allowedMethods)
    assertEquals(listOf("*"), cors.allowedHeaders)
    assertEquals(listOf("ETag"), cors.exposedHeaders)
    assertTrue(cors.allowCredentials!!)
  }
}