package io.correcta.assessment.api.messaging

/** Body of `session.ended`, published by assessment and consumed by workspace. */
data class SessionEndedMessage(
  val sessionId: String,
  val assessmentId: String,
  val studentProfileId: String,
  val state: String,
  /** Session event that ended the session: EXPIRED, CLOSED_BY_ARCHIVE or CLOSED_BY_FACULTY. */
  val reason: String,
  val endedAt: String,
)