package io.correcta.evaluation.models.response

import io.correcta.evaluation.entities.Evaluation

data class GetEvaluationResponse(
  val id: String,
  val createdAt: String,
  val updatedAt: String,
) {

  companion object {

    fun fromEvaluation(evaluation: Evaluation): GetEvaluationResponse = GetEvaluationResponse(
      id = evaluation.id!!,
      createdAt = evaluation.createdAt!!.toString(),
      updatedAt = evaluation.updatedAt!!.toString(),
    )
  }
}