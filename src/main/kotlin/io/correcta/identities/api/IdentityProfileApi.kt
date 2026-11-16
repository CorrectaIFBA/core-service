package io.correcta.identities.api

/**
 * Public API of the identity module for the other modules.
 *
 * Other modules use this package only: never the identity entities, repositories or services.
 */
interface IdentityProfileApi {

  /** The profile, or null when it does not exist. */
  fun findProfile(profileId: String): ProfileView?

  /** The found profiles by profile ID. Unknown IDs are absent from the map. */
  fun findProfiles(profileIds: Collection<String>): Map<String, ProfileView>

  /**
   * Up to [size] (1 to 20) active profiles whose name, login or e-mail contains [search] (at least 2 characters),
   * optionally of one [type]. Throws `BadRequestException` otherwise.
   */
  fun searchProfiles(search: String, type: String?, size: Int): List<ProfileView>
}