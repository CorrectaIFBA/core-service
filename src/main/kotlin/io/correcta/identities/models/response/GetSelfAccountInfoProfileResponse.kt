package io.correcta.identities.models.response

import io.correcta.identities.entities.InstitutionalProfileState
import io.correcta.identities.entities.InstitutionalProfileType

/** Profile part of [GetSelfAccountInfoResponse]. */
data class GetSelfAccountInfoProfileResponse(
  val profileId: String,

  val type: InstitutionalProfileType,
  val state: InstitutionalProfileState,
)