package io.correcta.cohort.api

/** One person of a cohort roster. [displayName] is null when the identity module does not find the profile. */
data class CohortRosterEntryView(
  val profileId: String,
  val displayName: String?,
  /** `STUDENT` or `FACULTY`; null for a profile that never joined the cohort. */
  val role: String?,
  /** False for a former member, or for a profile that never joined the cohort. */
  val current: Boolean,
)