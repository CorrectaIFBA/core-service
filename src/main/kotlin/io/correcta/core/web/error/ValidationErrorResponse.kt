package io.correcta.core.web.error

/** Error body of a failed bean validation, with one message per field. */
data class ValidationErrorResponse(
  val message: String,
  val errors: Map<String, String>,
)