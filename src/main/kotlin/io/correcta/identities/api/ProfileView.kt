package io.correcta.identities.api

/** Identity and eligibility data of an institutional profile. Enum values travel as their names. */
data class ProfileView(
  val profileId: String,
  val personId: String,
  /** `STUDENT`, `FACULTY` or `STAFF`. */
  val type: String,
  /** `PENDING`, `ACTIVE` or `INACTIVE`. */
  val state: String,
  val profileActive: Boolean,
  val credentialActive: Boolean,
  val displayName: String,
  val email: String,
  val login: String?,
)