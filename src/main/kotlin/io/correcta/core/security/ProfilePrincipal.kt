package io.correcta.core.security

/**
 * Authenticated profile of a request.
 *
 * Built by [HeaderAuthenticationFilter] from the [IdentityHeaders] the gateway sets, or by the identity module from a
 * JWT access token. Only the JWT sets [sessionId].
 */
data class ProfilePrincipal(
  val profileId: String,
  val personId: String? = null,
  /** `STUDENT`, `FACULTY` or `STAFF`. */
  val profileType: String? = null,
  val login: String? = null,
  val email: String? = null,
  /** Account session of the JWT. Null for gateway headers. */
  val sessionId: String? = null,
) {

  /** The JWT session. Use only on principals built from a JWT. */
  fun requireSessionId(): String = checkNotNull(sessionId) { "The principal has no session: it did not come from a JWT." }
}