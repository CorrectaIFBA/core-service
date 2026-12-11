package io.correcta.workspace.models.request

import io.correcta.evaluation.api.messaging.EvaluationPart
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty

/** Which student's submission to evaluate again, and which parts of it. */
data class ReevaluateSubmissionRequest(
  @field:Schema(description = "Profile id of the student whose submission is evaluated again.")
  @field:NotBlank(message = "O perfil do estudante é obrigatório")
  val profileId: String,

  @field:Schema(description = "Parts to evaluate again: the test cases, the criteria rated by the LLM, or both.")
  @field:NotEmpty(message = "Escolha ao menos uma parte da avaliação")
  val parts: Set<EvaluationPart>,

  @field:Schema(description = "Also clears every question grade of the student.")
  val clearGrades: Boolean = false,
)