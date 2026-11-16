package io.correcta.assessment.api

/** Test case with every field. The evaluation module sends it to evaluation-worker as is. */
data class AssessmentTestcaseView(
  val id: String,
  val questionId: String,
  val position: Int,
  val input: String?,
  val expectedOutput: String?,
  val timeLimitSeconds: Int,
  val memoryLimitMB: Int,
  /** `PUBLIC`, `PRIVATE` or `EVALUATION`. */
  val type: String,
  val createdAt: String,
  val updatedAt: String,
)