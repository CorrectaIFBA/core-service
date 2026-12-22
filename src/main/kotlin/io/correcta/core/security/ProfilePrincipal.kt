package io.correcta.core.security

/**
 * Authenticated profile of a request.
 *
 * Built by the identity module from the JWT access token.
 */
data class ProfilePrincipal(
  val profileId: String,
  /** `STUDENT`, `FACULTY` or `STAFF`. */
  val profileType: String? = null,
  /** Account session of the JWT. */
  val sessionId: String? = null,
) {

  /** The JWT session. Use only on principals built from a JWT. */
  fun requireSessionId(): String = checkNotNull(sessionId) { "The principal has no session: it did not come from a JWT." }
}