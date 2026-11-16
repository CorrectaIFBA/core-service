package io.correcta.identities.models.response

import io.correcta.identities.entities.InstitutionalProfile

/** Public credential data of an institutional profile. */
data class InstitutionalProfileCredentialsResponse(
  val login: String,
) {
  companion object {
    fun fromInstitutionalProfile(institutionalProfile: InstitutionalProfile): InstitutionalProfileCredentialsResponse = InstitutionalProfileCredentialsResponse(
      login = institutionalProfile.accountCredential!!.login,
    )
  }
}