package io.correcta.assessment.models.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

/** New weights of several criteria, one entry per criterion. */
data class BulkUpdateAssessmentQuestionCriterionRequest(
  @field:Schema(description = "Criteria to update, each with its own weight. Each criterion once.")
  @field:Size(min = 1, message = "Selecione ao menos um critério.")
  @field:Valid
  val criteria: List<CriterionWeight>,
) {

  /** New weight of one criterion. */
  data class CriterionWeight(
    @field:Schema(description = "ID of the criterion.", example = "criterion1")
    @field:NotBlank(message = "O ID do critério é obrigatório")
    val id: String,

    @field:Schema(description = "Weight of the criterion in the evaluation of the question.", example = "1.0")
    @field:NotNull(message = "O peso é obrigatório")
    @field:DecimalMin(value = "0", inclusive = false, message = "O peso deve ser maior que 0")
    val weight: Double?,
  )
}