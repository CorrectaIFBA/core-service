package io.correcta.assessment.api

/** Criterion with every field. The evaluation module sends it to evaluation-criteria-llm-gateway as is. */
data class AssessmentCriterionView(
  val id: String,
  val questionId: String,
  val title: String,
  val description: String,
  val weight: Double,
  val createdAt: String,
  val updatedAt: String,
)