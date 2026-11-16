package io.correcta.cohort.api

/** Current membership of a profile in a cohort. */
data class CohortMembershipView(
  val cohortId: String,
  /** `DRAFT`, `ACTIVE` or `ARCHIVED`. */
  val cohortStatus: String,
  val profileId: String,
  /** `STUDENT` or `FACULTY`. */
  val role: String,
) {

  /** Whether the member is faculty of the cohort. */
  fun isFaculty(): Boolean = role == "FACULTY"

  /** Whether the cohort is active. */
  fun isCohortActive(): Boolean = cohortStatus == "ACTIVE"
}