package io.correcta.cohort.service

import io.correcta.identities.api.IdentityProfileApi
import io.correcta.identities.api.ProfileView
import org.springframework.stereotype.Service

/** Profiles of the identity module ([IdentityProfileApi]), with the cohort eligibility rule. */
@Service
class IdentityProfileService(
  val identityProfileApi: IdentityProfileApi,
) {

  /** Returns the profile, or null when it does not exist. */
  fun findProfile(profileId: String): ProfileView? = identityProfileApi.findProfile(profileId)

  /** Returns the found profiles by profile ID. Missing IDs are absent from the map. */
  fun findProfiles(profileIds: Collection<String>): Map<String, ProfileView> = identityProfileApi.findProfiles(profileIds)

  /** Searches up to [size] profiles, optionally of one [type]. */
  fun searchProfiles(search: String, type: String?, size: Int): List<ProfileView> = identityProfileApi.searchProfiles(search, type, size)
}

/** Profile types that can join a cohort. */
val COHORT_PROFILE_TYPES = setOf("STUDENT", "FACULTY")

/** Tells if the profile is active, has an active credential and is a cohort profile type. */
fun ProfileView.isEligible(): Boolean = state == "ACTIVE" && profileActive && credentialActive && type in COHORT_PROFILE_TYPES