package io.correcta.identities.security.components.providers.profile

import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.security.ProfilePrincipal
import io.correcta.identities.config.properties.JsonWebTokenProperties
import io.correcta.identities.entities.InstitutionalProfileType
import io.jsonwebtoken.JwtException
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.stereotype.Component

/** Authenticates requests that carry a JWT access token. */
@Component
class ProfileAuthenticationProvider(
  jsonWebTokenProperties: JsonWebTokenProperties,
) {

  private val signingKey =
    Keys.hmacShaKeyFor(jsonWebTokenProperties.secret.toByteArray())

  /** Verifies the signature and expiry of [token] and returns its [ProfilePrincipal]. Throws [UnauthorizedException] when the token is malformed, tampered or expired. */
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

    val principal = ProfilePrincipal(
      profileId = claims.subject,
      profileType = claims["profile", String::class.java].let { InstitutionalProfileType.valueOf(it).name },
      sessionId = claims["sid", String::class.java],
    )

    return UsernamePasswordAuthenticationToken(principal, null, emptyList())
  }
}