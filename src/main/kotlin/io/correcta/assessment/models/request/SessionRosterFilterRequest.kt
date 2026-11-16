package io.correcta.assessment.models.request

import io.swagger.v3.oas.annotations.media.Schema

/** Filters of the faculty roster of an assessment. */
data class SessionRosterFilterRequest(
  @field:Schema(description = "Which part of the roster to list.", defaultValue = "FINISHED")
  val group: SessionRosterGroup = SessionRosterGroup.FINISHED,

  @field:Schema(description = "Part of the student name. Case and accents are ignored.")
  val search: String? = null,
)

/** Part of the roster: finished sessions, or students still working or not started yet. */
enum class SessionRosterGroup {
  /** Sessions that were submitted or expired. */
  FINISHED,

  /** Running sessions and current students without a session. */
  OPEN,
}