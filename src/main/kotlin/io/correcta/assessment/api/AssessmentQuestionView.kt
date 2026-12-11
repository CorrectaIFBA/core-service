package io.correcta.assessment.api

/** Question with the code draft of one language. Criteria are faculty-only data: never expose this view to students. */
data class AssessmentQuestionView(
  val id: String,
  val assessmentId: String,
  val statement: String,
  val language: String,
  val harness: String,
  val testcases: List<AssessmentTestcaseView>,
  val criteria: List<AssessmentCriterionView>,
)