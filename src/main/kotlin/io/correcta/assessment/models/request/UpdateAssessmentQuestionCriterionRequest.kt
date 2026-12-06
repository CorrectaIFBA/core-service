package io.correcta.assessment.models.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull

/** Body to replace the fields of a criterion. */
data class UpdateAssessmentQuestionCriterionRequest(
  @field:Schema(
    description = "Requirement the answer must meet, read by the LLM evaluation.",
    example = "Usa recursão para calcular o fatorial.",
  )
  @field:NotBlank(message = "A descrição é obrigatória")
  val description: String,

  @field:Schema(description = "Weight of the criterion in the evaluation of the question.", example = "1.0")
  @field:NotNull(message = "O peso é obrigatório")
  @field:DecimalMin(value = "0", inclusive = false, message = "O peso deve ser maior que 0")
  val weight: Double?,
)