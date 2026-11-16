package io.correcta.identities.models.response

/** Person part of [GetSelfAccountInfoResponse]. */
data class GetSelfAccountInfoPersonResponse(
  val personId: String,
  val firstName: String,
  val displayName: String,
)