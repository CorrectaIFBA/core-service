package io.correcta.assessment.api

/** A question of an assessment, without its statement or test cases. */
data class AssessmentQuestionSummaryView(
  val id: String,
  val position: Int,
  val title: String,
)