package io.correcta.identities.security

import io.correcta.core.exceptions.InternalServerErrorException
import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.identities.config.properties.JsonWebTokenProperties
import io.correcta.identities.entities.AccountActivation
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.repositories.AccountSessionRepository
import io.correcta.identities.security.components.providers.activation.ActivationRequestAuthenticationProvider
import io.correcta.identities.security.components.providers.activation.models.ActivationRequestPrincipal
import io.correcta.identities.security.components.providers.profile.ProfileAuthenticationProvider
import io.correcta.identities.service.AccountService
import io.correcta.identities.support.Fixtures
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Date
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProvidersTest {

  private val secret = "unit-test-secret-0123456789-0123456789"
  private val sessions = mockk<AccountSessionRepository> {
    every { existsActiveById(any()) } answers { firstArg<String>() == "session-1" }
  }

  @Test
  fun `activation provider authenticates active activations`() {
    val accountService = mockk<AccountService>()
    val provider = ActivationRequestAuthenticationProvider(accountService)
    val credential = Fixtures.profile().accountCredential!!
    val expiresAt = Instant.now().plus(1, ChronoUnit.DAYS)

    every { accountService.getActivationByToken("ok") } returns
      AccountActivation(id = "activation-1", accountCredential = credential, tokenHash = "h", expiresAt = expiresAt)
    every { accountService.getActivationByToken("expired") } returns
      AccountActivation(id = "activation-2", accountCredential = credential, tokenHash = "h", expiresAt = Instant.now().minusSeconds(1))
    every { accountService.getActivationByToken("no-id") } returns
      AccountActivation(accountCredential = credential, tokenHash = "h", expiresAt = expiresAt)
    every { accountService.getActivationByToken("no-credential-id") } returns
      AccountActivation(id = "activation-3", accountCredential = Fixtures.credential(Fixtures.profile(), id = null), tokenHash = "h", expiresAt = expiresAt)

    val authentication = provider.getAuthentication("ok")

    assertEquals(ActivationRequestPrincipal("activation-1", "credential-1"), authentication.principal)
    assertNull(authentication.credentials)
    assertTrue(authentication.isAuthenticated)
    assertThrows<UnauthorizedException> { provider.getAuthentication("expired") }
    assertEquals("Activation ID is null", assertThrows<InternalServerErrorException> { provider.getAuthentication("no-id") }.message)
    assertEquals("Credential ID is null", assertThrows<InternalServerErrorException> { provider.getAuthentication("no-credential-id") }.message)
  }

  @Test
  fun `profile provider reads the access token claims`() {
    val provider = ProfileAuthenticationProvider(JsonWebTokenProperties(secret = secret), sessions)
    val token = Jwts.builder()
      .setSubject("profile-1")
      .claim("sid", "session-1")
      .claim("profile", "FACULTY")
      .setExpiration(Date.from(Instant.now().plusSeconds(60)))
      .signWith(Keys.hmacShaKeyFor(secret.toByteArray()))
      .compact()

    val authentication = provider.getAuthentication(token)

    assertEquals(Fixtures.principal(type = InstitutionalProfileType.FACULTY), authentication.principal)
  }

  @Test
  fun `profile provider rejects invalid tokens with 401`() {
    val provider = ProfileAuthenticationProvider(JsonWebTokenProperties(secret = secret), sessions)
    val valid = Jwts.builder()
      .setSubject("profile-1")
      .claim("profile", "FACULTY")
      .setExpiration(Date.from(Instant.now().plusSeconds(60)))
      .signWith(Keys.hmacShaKeyFor(secret.toByteArray()))
      .compact()
    val expired = Jwts.builder()
      .setSubject("profile-1")
      .claim("profile", "FACULTY")
      .setExpiration(Date.from(Instant.now().minusSeconds(60)))
      .signWith(Keys.hmacShaKeyFor(secret.toByteArray()))
      .compact()

    listOf("nope", "$valid-tampered", expired, " ").forEach { token ->
      assertThrows<UnauthorizedException> { provider.getAuthentication(token) }
    }
  }

  @Test
  fun `profile provider rejects tokens without an active session`() {
    val provider = ProfileAuthenticationProvider(JsonWebTokenProperties(secret = secret), sessions)

    listOf("revoked", null).forEach { sessionId ->
      val token = Jwts.builder()
        .setSubject("profile-1")
        .claim("sid", sessionId)
        .claim("profile", "FACULTY")
        .setExpiration(Date.from(Instant.now().plusSeconds(60)))
        .signWith(Keys.hmacShaKeyFor(secret.toByteArray()))
        .compact()

      assertThrows<UnauthorizedException> { provider.getAuthentication(token) }
    }
  }
}