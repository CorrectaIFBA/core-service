package io.correcta.assessment.api

/** Submission window of a student session. */
data class SessionSubmissionStatusView(
  val sessionId: String,
  val state: String,
  val expiresAt: String?,
  val finishedAt: String?,
  val acceptsSubmissions: Boolean,
  val late: Boolean,
)