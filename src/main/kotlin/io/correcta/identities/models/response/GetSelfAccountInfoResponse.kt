package io.correcta.identities.models.response

import io.correcta.identities.entities.AccountSession

/** Account, profile and person data of the authenticated session. */
data class GetSelfAccountInfoResponse(
  val account: GetSelfAccountInfoAccountResponse,
  val profile: GetSelfAccountInfoProfileResponse,
  val person: GetSelfAccountInfoPersonResponse,
) {

  companion object {

    fun fromSession(session: AccountSession): GetSelfAccountInfoResponse {
      val credential = session.accountCredential
      val profile = credential.institutionalProfile
      val person = profile.person

      return GetSelfAccountInfoResponse(
        account = GetSelfAccountInfoAccountResponse(
          login = credential.login,
          email = profile.email,
        ),
        profile = GetSelfAccountInfoProfileResponse(
          profileId = profile.id!!,
          type = profile.type,
          state = profile.state,
        ),
        person = GetSelfAccountInfoPersonResponse(
          personId = person.id!!,
          firstName = person.firstName,
          displayName = person.displayName,
        ),
      )
    }
  }
}