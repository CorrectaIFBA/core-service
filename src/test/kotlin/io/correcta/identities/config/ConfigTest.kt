package io.correcta.identities.config

import io.correcta.identities.config.properties.AccountActivationProperties
import io.correcta.identities.config.properties.FirstStaffAccountSetupProperties
import io.correcta.identities.config.properties.JsonWebTokenProperties
import io.correcta.identities.security.CryptographyConfig
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConfigTest {

  @Test
  fun `properties use the expected defaults`() {
    val firstAccount = FirstStaffAccountSetupProperties()

    assertEquals("admin@ifba.edu.br", firstAccount.email)
    assertEquals("admin@ifba.edu.br", firstAccount.login)
    assertEquals("Administrador", firstAccount.personName)
    assertEquals("000.000.000-00", firstAccount.personDocumentNumber)
    assertEquals(JsonWebTokenProperties("default-secret", 900, 604800), JsonWebTokenProperties())
    assertEquals("http://localhost:5173/activate-account", AccountActivationProperties().baseUrl)
  }

  @Test
  fun `activation url appends the token to the base url`() {
    assertEquals("https://app.dev/activate/abc", AccountActivationProperties("https://app.dev/activate").activationUrl("abc"))
    assertEquals("https://app.dev/activate/abc", AccountActivationProperties("https://app.dev/activate/").activationUrl("abc"))
  }

  @Test
  fun `beans are configured`() {
    assertTrue(CryptographyConfig().passwordEncoder().let { it.matches("secret", it.encode("secret")) })
  }
}