package io.correcta.evaluation.service

import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.config.PreviewExecutionProperties
import jakarta.validation.Validator
import org.springframework.stereotype.Component

/** Rejects a trigger with missing fields or a language the runner does not accept. */
@Component
class TriggerEvaluationRequestValidator(
  val properties: PreviewExecutionProperties,
  val validator: Validator,
) {

  fun validate(request: TriggerEvaluationRequest) {
    val violations = validator.validate(request)

    if (violations.isNotEmpty()) {
      throw IllegalArgumentException("Invalid request: ${violations.joinToString(", ") { "${it.propertyPath}: ${it.message}" }}")
    }

    if (properties.allowedLanguages.isNotEmpty() && properties.allowedLanguages.none { it.equals(request.language, ignoreCase = true) }) {
      throw IllegalArgumentException("Invalid request: unsupported language ${request.language}.")
    }
  }
}