package io.correcta.assessment.models.response

import io.correcta.assessment.entities.AssessmentQuestionResult
import java.math.BigDecimal

/** Score and faculty comment of one student in one question. */
data class GetAssessmentQuestionResultResponse(
  val id: String,
  val questionId: String,
  val studentProfileId: String,
  val score: BigDecimal?,
  val comment: String?,
  val gradedByProfileId: String?,
  val gradedAt: String?,
  val createdAt: String,
  val updatedAt: String,
) {

  companion object {

    /** Maps a saved [AssessmentQuestionResult]. */
    fun fromResult(result: AssessmentQuestionResult): GetAssessmentQuestionResultResponse = GetAssessmentQuestionResultResponse(
      id = result.id!!,
      questionId = result.question.id!!,
      studentProfileId = result.studentProfileId,
      score = result.score,
      comment = result.comment,
      gradedByProfileId = result.gradedByProfileId,
      gradedAt = result.gradedAt?.toString(),
      createdAt = result.createdAt!!.toString(),
      updatedAt = result.updatedAt!!.toString(),
    )
  }
}