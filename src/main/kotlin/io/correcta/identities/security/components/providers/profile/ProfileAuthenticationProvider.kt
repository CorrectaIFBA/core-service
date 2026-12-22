package io.correcta.identities.security.components.providers.profile

import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.security.ProfilePrincipal
import io.correcta.identities.config.properties.JsonWebTokenProperties
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.repositories.AccountSessionRepository
import io.jsonwebtoken.JwtException
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.stereotype.Component

/** Authenticates requests that carry a JWT access token. */
@Component
class ProfileAuthenticationProvider(
  jsonWebTokenProperties: JsonWebTokenProperties,
  private val accountSessionRepository: AccountSessionRepository,
) {

  private val signingKey =
    Keys.hmacShaKeyFor(jsonWebTokenProperties.secret.toByteArray())

  /**
   * Verifies the signature and expiry of [token] and its account session, and returns its [ProfilePrincipal].
   *
   * Throws [UnauthorizedException] when the token is malformed, tampered or expired, or when the session is
   * missing, revoked or expired, so a logout takes effect before the token expires.
   */
  fun getAuthentication(token: String): UsernamePasswordAuthenticationToken {
    val claims = try {
      Jwts.parserBuilder()
        .setSigningKey(signingKey)
        .build()
        .parseClaimsJws(token)
        .body
    } catch (exception: JwtException) {
      throw UnauthorizedException("Token de acesso inválido ou expirado.")
    } catch (exception: IllegalArgumentException) {
      // Blank token.
      throw UnauthorizedException("Token de acesso inválido ou expirado.")
    }

    val sessionId = claims["sid", String::class.java]
    if (sessionId == null || !accountSessionRepository.existsActiveById(sessionId)) {
      throw UnauthorizedException("A sessão foi encerrada. Por favor, faça login novamente.")
    }

    val principal = ProfilePrincipal(
      profileId = claims.subject,
      profileType = claims["profile", String::class.java].let { InstitutionalProfileType.valueOf(it).name },
      sessionId = sessionId,
    )

    return UsernamePasswordAuthenticationToken(principal, null, emptyList())
  }
}