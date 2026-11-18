package io.correcta.assessment.models.response

import io.correcta.assessment.entities.AssessmentQuestionResult
import io.correcta.assessment.entities.AssessmentQuestionResultLog
import java.math.BigDecimal

/** One past version of the score and comment of a question result. */
data class GetAssessmentQuestionResultLogResponse(
  val id: String,
  val resultId: String,
  val questionId: String,
  val score: BigDecimal?,
  val comment: String?,
  val updatedByProfileId: String?,
  val createdAt: String,
) {

  companion object {

    /** Maps a saved [AssessmentQuestionResultLog]. */
    fun fromLog(log: AssessmentQuestionResultLog): GetAssessmentQuestionResultLogResponse = GetAssessmentQuestionResultLogResponse(
      id = log.id!!,
      resultId = log.result.id!!,
      questionId = log.result.question.id!!,
      score = log.score,
      comment = log.comment,
      updatedByProfileId = log.updatedByProfileId,
      createdAt = log.createdAt!!.toString(),
    )

    /** Creates a new [AssessmentQuestionResultLog] from this response. */
    fun toLogEntry(result: AssessmentQuestionResult, updatedByProfileId: String): AssessmentQuestionResultLog = AssessmentQuestionResultLog(
      result = result,
      score = result.score,
      comment = result.comment,
      updatedByProfileId = updatedByProfileId,
    )
  }
}