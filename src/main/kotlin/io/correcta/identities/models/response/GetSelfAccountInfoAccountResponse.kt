package io.correcta.identities.models.response

/** Account part of [GetSelfAccountInfoResponse]. */
data class GetSelfAccountInfoAccountResponse(
  val login: String,
  val email: String,
)