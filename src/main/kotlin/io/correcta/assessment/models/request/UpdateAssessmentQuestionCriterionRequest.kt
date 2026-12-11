package io.correcta.assessment.models.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

/** Body to replace the fields of a criterion. */
data class UpdateAssessmentQuestionCriterionRequest(
  @field:Schema(description = "Short name of the criterion, in up to 10 words.", example = "Fatorial recursivo")
  @field:NotBlank(message = "O título é obrigatório")
  @field:Size(max = 120, message = "O título deve ter no máximo 120 caracteres")
  val title: String,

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