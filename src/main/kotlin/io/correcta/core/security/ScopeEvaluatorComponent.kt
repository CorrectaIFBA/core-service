package io.correcta.core.security

import io.correcta.core.exceptions.InternalServerErrorException
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component

/** Reads the caller [ProfilePrincipal] from the security context. */
@Component("scopeEvaluator")
class ScopeEvaluatorComponent {

  /** Tells if the request has an authenticated profile. */
  fun isLoggedUser(): Boolean = currentProfile() != null

  /** Tells if the caller profile type is [profileType], case-insensitive. */
  fun isProfileType(profileType: String): Boolean = currentProfile()?.profileType.equals(profileType, ignoreCase = true)

  /** Tells if the caller profile type is one of [profileTypes], case-insensitive. */
  fun isAnyProfileType(vararg profileTypes: String): Boolean = profileTypes.any { isProfileType(it) }

  /** Returns the caller profile, or null for anonymous requests. */
  fun currentProfile(): ProfilePrincipal? = currentAuthentication()?.principal as? ProfilePrincipal

  /** Returns the caller profile. Use only behind [io.correcta.core.security.annotations.IsLoggedUser]. */
  fun authenticatedProfile(): ProfilePrincipal = currentProfile()
    ?: throw InternalServerErrorException("Falha ao recuperar o principal da autenticação")

  private fun currentAuthentication(): Authentication? = SecurityContextHolder.getContext().authentication
    ?.takeIf { it.isAuthenticated }
}