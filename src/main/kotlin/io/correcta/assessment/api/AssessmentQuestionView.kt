package io.correcta.assessment.api

/** Question with the code draft of one language. */
data class AssessmentQuestionView(
  val id: String,
  val assessmentId: String,
  val language: String,
  val harness: String,
  val testcases: List<AssessmentTestcaseView>,
)