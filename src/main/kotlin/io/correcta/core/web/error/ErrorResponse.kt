package io.correcta.core.web.error

/** Error body returned by every failed request. */
data class ErrorResponse(
  val message: String,
)