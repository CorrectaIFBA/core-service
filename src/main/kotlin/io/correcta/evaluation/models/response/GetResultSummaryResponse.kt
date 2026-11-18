package io.correcta.evaluation.models.response

import io.correcta.evaluation.entities.EvaluationStatus

/**
 * Result of a student's attempt: the mean of the percentages of every question of the assessment.
 * A question without a final evaluation counts as 0.
 *
 * Students get [status] and [percentage] only, and [status] is HIDDEN when the assessment does not let them see their
 * score. The cohort's faculty also get [questions].
 */
data class GetResultSummaryResponse(
  val studentProfileId: String,
  val status: ResultSummaryStatus,
  /** Mean of the questions' percentages, from 0 to 100. Null unless [status] is READY. */
  val percentage: Double?,
  /** Faculty only: one entry per question, ordered by position. */
  val questions: List<Question>?,
) {

  data class Question(
    val questionId: String,
    val position: Int,
    val title: String,
    /** Status of the question's latest final evaluation; null when the question has none. */
    val status: EvaluationStatus?,
    /** Share of test cases passed, from 0 to 100. 0 without an evaluation; null until the evaluation completes. */
    val percentage: Double?,
  )
}

enum class ResultSummaryStatus {
  /** Some evaluation is still queued or running. */
  PENDING,

  /** Every question has its percentage. */
  READY,

  /** Some evaluation ended without a percentage, or the assessment has no questions. */
  UNAVAILABLE,

  /** The assessment does not let students see their score, or holds it back until every question has a grade. */
  HIDDEN,
}