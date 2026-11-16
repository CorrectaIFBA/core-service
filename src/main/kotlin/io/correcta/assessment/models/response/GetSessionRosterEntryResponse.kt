package io.correcta.assessment.models.response

import io.swagger.v3.oas.annotations.media.Schema

/** One student of the roster of an assessment, with the session when it exists. */
data class GetSessionRosterEntryResponse(
  val studentProfileId: String,
  @field:Schema(description = "Null when identity-service does not return the profile.")
  val displayName: String?,
  @field:Schema(description = "False when the student left the cohort after starting.")
  val currentMember: Boolean,
  @field:Schema(description = "1 for the first attempt, plus one per reopening. 0 before the student starts.")
  val attempt: Int,
  @field:Schema(description = "Seconds from the start to the end, or to now while running. Null before the student starts.")
  val elapsedSeconds: Long?,
  @field:Schema(description = "Null before the student starts.")
  val session: GetAssessmentSessionResponse?,
)