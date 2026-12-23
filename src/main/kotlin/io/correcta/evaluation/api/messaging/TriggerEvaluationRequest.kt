package io.correcta.evaluation.api.messaging

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.PositiveOrZero

data class TriggerEvaluationRequest(
  @field:Schema(description = "Evaluation type. PARTIAL saves result in the Redis cache, FINAL saves result in the database and sends the result to the assessment service.", example = "PARTIAL")
  @field:NotNull(message = "The evaluation type is required")
  var type: EvaluationType,

  @field:Schema(description = "Submitted source code.")
  @field:NotBlank(message = "The source code is required")
  val sourceCode: String,

  @field:Schema(description = "Programming language of the source code.", example = "C")
  @field:NotBlank(message = "The programming language is required")
  val language: String,

  @field:Schema(description = "Workspace code revision being executed.")
  @field:PositiveOrZero(message = "The revision must not be negative")
  val revision: Long,

  @field:Schema(description = "Submission id. Optional, used only for FINAL evaluations.")
  val submissionId: String? = null,

  @field:Schema(description = "Workspace id.")
  @field:NotBlank(message = "The workspace id is required")
  val workspaceId: String,

  @field:Schema(description = "Assessment id.")
  @field:NotBlank(message = "The assessment id is required")
  val assessmentId: String,

  @field:Schema(description = "Assessment question id.")
  @field:NotBlank(message = "The assessment question id is required")
  val questionId: String,

  @field:Schema(description = "Profile id of the student.")
  @field:NotBlank(message = "The profile id is required")
  val studentProfileId: String,

  @field:Schema(description = "FINAL only. The parts to run again on the submission's existing evaluation; null for its first evaluation.")
  val reevaluatedParts: Set<EvaluationPart>? = null,

  @field:Schema(description = "With TEST_CASES in reevaluatedParts: the only test cases to run again, keeping the results of the others; null runs every one.")
  val reevaluatedTestCaseIds: Set<String>? = null,
)