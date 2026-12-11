package io.correcta.assessment.models.response

import io.correcta.assessment.entities.AssessmentQuestionCriterion

/** Criterion of a question. */
data class GetAssessmentQuestionCriterionResponse(
  val id: String,
  val questionId: String,
  val title: String,
  val description: String,
  val weight: Double,
  val createdAt: String,
  val updatedAt: String,
) {

  companion object {

    /** Maps a saved [AssessmentQuestionCriterion]. */
    fun fromCriterion(criterion: AssessmentQuestionCriterion): GetAssessmentQuestionCriterionResponse = GetAssessmentQuestionCriterionResponse(
      id = criterion.id!!,
      questionId = criterion.question.id!!,
      title = criterion.title,
      description = criterion.description,
      weight = criterion.weight,
      createdAt = criterion.createdAt!!.toString(),
      updatedAt = criterion.updatedAt!!.toString(),
    )
  }
}