package io.correcta.identities.service

import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.identities.config.properties.JsonWebTokenProperties
import io.correcta.identities.entities.AccountCredential
import io.correcta.identities.entities.AccountRefreshToken
import io.correcta.identities.entities.AccountSession
import io.correcta.identities.models.request.GeneratedToken
import io.correcta.identities.models.response.TokenResponse
import io.correcta.identities.repositories.AccountRefreshTokenRepository
import io.correcta.identities.utils.HashExt.toSha256Hash
import io.correcta.identities.utils.TokenExt.generateSecureStatelessToken
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.stereotype.Service
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.UUID

/** Issues, validates and rotates JWT access tokens and opaque refresh tokens. */
@Service
class TokenService(
  val refreshTokenRepository: AccountRefreshTokenRepository,
  val properties: JsonWebTokenProperties,
) {

  private val signingKey = Keys.hmacShaKeyFor(properties.secret.toByteArray())

  /** Issues a new access token and a new refresh token for [session]. */
  fun issueTokens(credential: AccountCredential, session: AccountSession): TokenResponse {
    val accessToken = generateAccessToken(credential, requireNotNull(session.id))
    val refreshToken = saveNewRefreshToken(session, Instant.now())

    return buildTokenResponse(accessToken, refreshToken)
  }

  /**
   * Finds the refresh token of [rawToken] with a write lock. Call inside a transaction, so that the
   * same refresh token cannot be consumed concurrently. Throws [UnauthorizedException] (401) when it is unknown.
   */
  fun findRefreshTokenForUpdate(rawToken: String): AccountRefreshToken = refreshTokenRepository.findByTokenHashForUpdate(rawToken.toSha256Hash())
    ?: throw UnauthorizedException("Refresh token inválido.")

  /** Throws [UnauthorizedException] (401) when [refreshToken] is revoked, used or expired. */
  fun validateRefreshToken(refreshToken: AccountRefreshToken) {
    if (refreshToken.revokedAt != null) {
      throw UnauthorizedException("Refresh token revogado.")
    }

    if (refreshToken.usedAt != null) {
      throw UnauthorizedException("Refresh token já utilizado.")
    }

    if (refreshToken.expiresAt?.isAfter(Instant.now()) != true) {
      throw UnauthorizedException("Refresh token expirado.")
    }
  }

  /** Consumes [previousRefreshToken], links it to a new refresh token and issues a new access token for the same [session]. */
  fun rotateTokens(session: AccountSession, previousRefreshToken: AccountRefreshToken): TokenResponse {
    val sessionId = requireNotNull(session.id)
    val now = Instant.now()
    val newRefreshToken = saveNewRefreshToken(session, now)

    previousRefreshToken.usedAt = now
    previousRefreshToken.replacedBy = newRefreshToken.entity

    refreshTokenRepository.save(previousRefreshToken)

    val accessToken = generateAccessToken(session.accountCredential, sessionId)

    return buildTokenResponse(accessToken, newRefreshToken)
  }

  /** Signed JWT whose subject is the profile of [credential], with the session id and profile type as claims. */
  private fun generateAccessToken(credential: AccountCredential, sessionId: String): GeneratedToken {
    val profile = credential.institutionalProfile
    val now = Instant.now()
    val expiration = now.plusSeconds(properties.accessTokenDuration)

    val token = Jwts.builder()
      .setSubject(profile.id!!)
      .setId(UUID.randomUUID().toString())
      .claim("sid", sessionId)
      .claim("type", "access")
      .claim("profile", profile.type.name)
      .setIssuedAt(Date.from(now))
      .setExpiration(Date.from(expiration))
      .signWith(signingKey)
      .compact()

    return GeneratedToken(token = token, expiresInSeconds = ChronoUnit.SECONDS.between(now, expiration))
  }

  /** Stores the hash of a new random refresh token of [session] and returns the raw token. */
  private fun saveNewRefreshToken(session: AccountSession, now: Instant): GeneratedRefreshToken {
    val rawToken = generateSecureStatelessToken()

    val entity = refreshTokenRepository.save(
      AccountRefreshToken(
        session = session,
        tokenHash = rawToken.toSha256Hash(),
        expiresAt = now.plusSeconds(properties.refreshTokenDuration),
      ),
    )

    return GeneratedRefreshToken(token = rawToken, expiresInSeconds = properties.refreshTokenDuration, entity = entity)
  }

  private fun buildTokenResponse(accessToken: GeneratedToken, refreshToken: GeneratedRefreshToken): TokenResponse = TokenResponse(
    tokenType = TOKEN_TYPE,
    accessToken = accessToken.token,
    accessTokenExpiresInSeconds = accessToken.expiresInSeconds,
    refreshToken = refreshToken.token,
    refreshTokenExpiresInSeconds = refreshToken.expiresInSeconds,
  )

  private data class GeneratedRefreshToken(
    val token: String,
    val expiresInSeconds: Long,
    val entity: AccountRefreshToken,
  )

  companion object {
    private const val TOKEN_TYPE = "Bearer"
  }
}