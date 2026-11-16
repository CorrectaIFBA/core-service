package io.correcta.cohort.api

/**
 * Public API of the cohort module for the other modules.
 *
 * Other modules use this package only: never the cohort entities, repositories or services.
 */
interface CohortMembershipApi {

  /** Current membership of [profileId] in [cohortId], or null when the profile is not a current member. */
  fun findCurrentMembership(cohortId: String, profileId: String): CohortMembershipView?

  /**
   * Every current student of [cohortId], plus the [extraProfileIds] (current or former members), with display names.
   */
  fun findRoster(cohortId: String, extraProfileIds: Collection<String>): List<CohortRosterEntryView>
}