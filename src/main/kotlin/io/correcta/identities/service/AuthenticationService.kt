package io.correcta.identities.service

import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ForbiddenException
import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.identities.entities.AccountCredential
import io.correcta.identities.entities.InstitutionalProfileState
import io.correcta.identities.models.request.ClientInfo
import io.correcta.identities.models.request.LoginUserRequest
import io.correcta.identities.models.response.TokenResponse
import io.correcta.identities.repositories.AccountCredentialRepository
import io.correcta.identities.repositories.AccountRefreshTokenRepository
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/** Login, logout and token refresh. */
@Service
class AuthenticationService(
  val accountCredentialRepository: AccountCredentialRepository,
  val accountRefreshTokenRepository: AccountRefreshTokenRepository,
  val passwordEncoder: PasswordEncoder,
  val sessionService: SessionService,
  val tokenService: TokenService,
) {

  /**
   * Validates the login and password, opens a session and issues its tokens.
   *
   * Throws [BadRequestException] (400) for invalid credentials and [ForbiddenException] (403) when the profile is not ACTIVE.
   */
  @Transactional
  fun loginWithPassword(request: LoginUserRequest, clientInfo: ClientInfo): TokenResponse {
    val credential = findCredentialMatchingPassword(request)

    if (credential.institutionalProfile.state != InstitutionalProfileState.ACTIVE) {
      throw ForbiddenException("O perfil institucional associado a este login não está ativo.")
    }

    val session = sessionService.createSession(credential, clientInfo)

    return tokenService.issueTokens(credential, session)
  }

  /** Validates [rawRefreshToken] and its session, then rotates the tokens. Throws [UnauthorizedException] (401) when any check fails. */
  @Transactional
  fun refreshTokens(rawRefreshToken: String): TokenResponse {
    val refreshToken = tokenService.findRefreshTokenForUpdate(rawRefreshToken)
    val session = sessionService.getActiveSession(requireNotNull(refreshToken.session.id))

    tokenService.validateRefreshToken(refreshToken)

    return tokenService.rotateTokens(session, refreshToken)
  }

  /** Revokes the session [sessionId] and all of its refresh tokens. */
  @Transactional
  fun logout(sessionId: String) {
    sessionService.revokeSession(sessionId, reason = "USER_LOGOUT")

    accountRefreshTokenRepository.revokeAllBySessionId(sessionId = sessionId, revokedAt = Instant.now())
  }

  /** Unknown logins are compared against a dummy hash, so they take as long as wrong passwords. */
  private fun findCredentialMatchingPassword(request: LoginUserRequest): AccountCredential {
    val credential = accountCredentialRepository.findByLogin(request.login)
    val passwordHash = credential?.password

    if (credential == null || passwordHash == null) {
      passwordEncoder.matches(request.password, DUMMY_PASSWORD_HASH)

      throw BadRequestException("Login ou senha inválidos.")
    }

    if (!passwordEncoder.matches(request.password, passwordHash)) {
      throw BadRequestException("Login ou senha inválidos.")
    }

    return credential
  }

  companion object {
    private const val DUMMY_PASSWORD_HASH = "$2a$10\$xql3MAAnti1TRq2ZP2VmQuARfFIFPdRYv7LWxFFbuaAELrWCOIQOG"
  }
}