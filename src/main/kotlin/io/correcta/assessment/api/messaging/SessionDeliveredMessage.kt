package io.correcta.assessment.api.messaging

/** Body of `session.delivered`, published by workspace and consumed by assessment. */
data class SessionDeliveredMessage(
  val assessmentId: String,
  val studentProfileId: String,
  val deliveredAt: String,
)