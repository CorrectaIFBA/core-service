package io.correcta.identities.security

import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.security.ScopeEvaluatorComponent
import io.correcta.core.security.SecurityAspect
import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.security.annotations.IsProfileType
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.security.annotations.IsAccountActivationRequest
import io.correcta.identities.security.components.IdentityRequestAspect
import io.correcta.identities.security.components.providers.activation.models.ActivationRequestAuthentication
import io.correcta.identities.security.components.providers.activation.models.ActivationRequestPrincipal
import io.correcta.identities.support.Fixtures
import io.mockk.every
import io.mockk.mockk
import org.aspectj.lang.JoinPoint
import org.aspectj.lang.reflect.MethodSignature
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.security.core.context.SecurityContextHolder

class IdentityRequestAspectTest {

  interface SecuredApi {
    @IsAccountActivationRequest
    fun activation()

    @IsLoggedUser
    @IsProfileType("STAFF")
    fun staff()

    fun open()
  }

  class SecuredController : SecuredApi {
    override fun activation() = Unit
    override fun staff() = Unit
    override fun open() = Unit
  }

  private val aspect = IdentityRequestAspect()
  private val coreAspect = SecurityAspect(ScopeEvaluatorComponent())

  @AfterEach
  fun clearContext() = SecurityContextHolder.clearContext()

  @Test
  fun `activation endpoints need the activation token`() {
    assertThrows<UnauthorizedException> { aspect.authorize(joinPoint("activation")) }
    assertDoesNotThrow { aspect.authorize(joinPoint("open")) }

    Fixtures.authenticateAs(Fixtures.principal())
    assertThrows<UnauthorizedException> { aspect.authorize(joinPoint("activation")) }
  }

  @Test
  fun `the activation token passes its endpoint only while authenticated`() {
    SecurityContextHolder.getContext().authentication = ActivationRequestAuthentication(ActivationRequestPrincipal("a", "c"))
    assertDoesNotThrow { aspect.authorize(joinPoint("activation")) }

    SecurityContextHolder.getContext().authentication = ActivationRequestAuthentication(ActivationRequestPrincipal("a", "c")).apply { isAuthenticated = false }
    assertThrows<UnauthorizedException> { aspect.authorize(joinPoint("activation")) }
  }

  @Test
  fun `the JWT principal works with the shared profile annotations`() {
    Fixtures.authenticateAs(Fixtures.principal(type = InstitutionalProfileType.STAFF))
    assertDoesNotThrow { coreAspect.authorize(joinPoint("staff")) }

    Fixtures.authenticateAs(Fixtures.principal(type = InstitutionalProfileType.STUDENT))
    assertThrows<AuthorizationDeniedException> { coreAspect.authorize(joinPoint("staff")) }

    SecurityContextHolder.getContext().authentication = ActivationRequestAuthentication(ActivationRequestPrincipal("a", "c"))
    assertThrows<UnauthorizedException> { coreAspect.authorize(joinPoint("staff")) }
  }

  private fun joinPoint(methodName: String): JoinPoint {
    val signature = mockk<MethodSignature> { every { method } returns SecuredController::class.java.getMethod(methodName) }

    return mockk {
      every { this@mockk.signature } returns signature
      every { target } returns SecuredController()
    }
  }
}