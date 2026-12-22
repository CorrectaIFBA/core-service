package io.correcta.identities

import io.correcta.identities.entities.AccountCredential
import io.correcta.identities.entities.AccountSession
import io.correcta.identities.entities.InstitutionalProfile
import io.correcta.identities.entities.InstitutionalProfileState
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.entities.Person
import io.correcta.identities.repositories.AccountCredentialRepository
import io.correcta.identities.repositories.AccountSessionRepository
import io.correcta.identities.repositories.InstitutionalProfileRepository
import io.correcta.identities.repositories.PersonRepository
import io.correcta.identities.service.TokenService
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.security.web.FilterChainProxy
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.options
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The JWT is the only credential of every module; there is no gateway in front of the application. */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class JwtAuthenticationTests(
  @Autowired private val mockMvc: MockMvc,
  @Autowired private val filterChainProxy: FilterChainProxy,
  @Autowired @Qualifier("requestMappingHandlerMapping") private val handlerMapping: RequestMappingHandlerMapping,
  @Autowired private val tokenService: TokenService,
  @Autowired private val personRepository: PersonRepository,
  @Autowired private val profileRepository: InstitutionalProfileRepository,
  @Autowired private val credentialRepository: AccountCredentialRepository,
  @Autowired private val sessionRepository: AccountSessionRepository,
) {

  private lateinit var session: AccountSession
  private lateinit var token: String

  @BeforeEach
  fun signIn() {
    val person = personRepository.save(Person(documentNumber = "52998224725", legalName = "Ana Maria Silva", socialName = null))
    val profile = profileRepository.save(
      InstitutionalProfile(person = person, type = InstitutionalProfileType.STUDENT, email = "jwt@ifba.edu.br", state = InstitutionalProfileState.ACTIVE),
    )
    val credential = credentialRepository.save(AccountCredential(institutionalProfile = profile, login = "jwt.student"))

    session = sessionRepository.save(AccountSession(accountCredential = credential, expiresAt = Instant.now().plusSeconds(3600)))
    token = tokenService.issueTokens(credential, session).accessToken
  }

  @Test
  fun `every endpoint and the websocket go through the same chain`() {
    val patterns = handlerMapping.handlerMethods
      .filter { (_, handler) -> handler.beanType.packageName.startsWith("io.correcta.") }
      .flatMap { (info, _) -> info.patternValues }
    assertTrue(patterns.isNotEmpty())
    assertEquals(1, filterChainProxy.filterChains.size)

    (patterns + "/ws/workspaces/x/previews").forEach { pattern ->
      assertTrue(filterChainProxy.filterChains.single().matches(MockHttpServletRequest("GET", pattern)), pattern)
    }
  }

  @Test
  fun `the token authenticates in the modules outside identity`() {
    PROTECTED_PATHS.forEach { path ->
      mockMvc.get(path) { header("Authorization", "Bearer $token") }.andExpect { status { isOk() } }
      mockMvc.get(path) { cookie(Cookie("correcta-access-token", token)) }.andExpect { status { isOk() } }
    }
  }

  @Test
  fun `identity headers are ignored`() {
    PROTECTED_PATHS.forEach { path ->
      mockMvc.get(path) {
        header("X-User-Id", "forged")
        header("X-User-Profile-Type", "STAFF")
      }.andExpect { status { isUnauthorized() } }
    }
  }

  @Test
  fun `a revoked session ends the token before it expires`() {
    session.revoke("TEST")
    sessionRepository.saveAndFlush(session)

    PROTECTED_PATHS.forEach { path ->
      mockMvc.get(path) { header("Authorization", "Bearer $token") }.andExpect { status { isUnauthorized() } }
    }
  }

  @Test
  fun `cors covers the modules outside identity`() {
    mockMvc.options("/cohorts") {
      header("Origin", "http://localhost:5173")
      header("Access-Control-Request-Method", "GET")
      header("Access-Control-Request-Headers", "authorization,if-match")
    }.andExpect {
      status { isOk() }
      header { string("Access-Control-Allow-Origin", "http://localhost:5173") }
    }
    mockMvc.get("/cohorts") {
      header("Origin", "https://evil.dev")
      header("Authorization", "Bearer $token")
    }.andExpect { status { isForbidden() } }
  }

  companion object {
    private val PROTECTED_PATHS = listOf("/cohorts", "/assessment-sessions/me")
  }
}