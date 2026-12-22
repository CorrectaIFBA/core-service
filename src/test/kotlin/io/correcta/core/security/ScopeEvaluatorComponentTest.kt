package io.correcta.core.security

import io.correcta.core.exceptions.InternalServerErrorException
import io.correcta.core.security.ProfilePrincipal
import io.correcta.core.security.ScopeEvaluatorComponent
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScopeEvaluatorComponentTest {

  private val evaluator = ScopeEvaluatorComponent()
  private val student = ProfilePrincipal("p1", "STUDENT")

  @AfterEach
  fun clear() = SecurityContextHolder.clearContext()

  @Test
  fun `no authentication means no profile`() {
    assertFalse(evaluator.isLoggedUser())
    assertFalse(evaluator.isProfileType("STUDENT"))
    assertNull(evaluator.currentProfile())
  }

  @Test
  fun `authenticated profile is logged in and matches its type ignoring case`() {
    SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(student, null, emptyList())

    assertTrue(evaluator.isLoggedUser())
    assertTrue(evaluator.isProfileType("student"))
    assertFalse(evaluator.isProfileType("FACULTY"))
    assertTrue(evaluator.isAnyProfileType("FACULTY", "student"))
    assertFalse(evaluator.isAnyProfileType("FACULTY"))
    assertEquals(student, evaluator.currentProfile())
  }

  @Test
  fun `unauthenticated token is ignored`() {
    SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(student, null)

    assertNull(evaluator.currentProfile())
  }

  @Test
  fun `principal of another type is ignored`() {
    SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken("user", null, emptyList())

    assertNull(evaluator.currentProfile())
  }

  @Test
  fun `authenticated profile requires a profile`() {
    assertThrows<InternalServerErrorException> { evaluator.authenticatedProfile() }

    SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(student, null, emptyList())
    assertEquals(student, evaluator.authenticatedProfile())
  }

  @Test
  fun `the session id is required only when asked for`() {
    assertThrows<IllegalStateException> { ProfilePrincipal("p1").requireSessionId() }
    assertEquals("s1", ProfilePrincipal("p1", sessionId = "s1").requireSessionId())
  }
}