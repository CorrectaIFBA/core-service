package io.correcta.evaluation.models.response

import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.models.enums.TestcaseType

/**
 * Final evaluation of the latest submission of one question.
 *
 * Students get only [status] and [percentage], and the percentage only when the assessment lets them see their score.
 * Faculty also get the counts, the compilation outcome and every test
 * case result; those fields are null for students.
 */
data class GetSubmissionResultResponse(
  val questionId: String,
  val evaluationId: String,
  val submissionId: String,
  /** Draft revision of the submission that was evaluated. */
  val revision: Long,
  val status: EvaluationStatus,
  /** Share of test cases passed, from 0 to 100. Null until the evaluation completes. */
  val percentage: Double?,
  val passedCount: Int?,
  val totalCount: Int?,
  val compilationSucceeded: Boolean?,
  val compilationMessage: String?,
  val errorMessage: String?,
  val testCases: List<TestCase>?,
  val evaluatedAt: String,
) {

  data class TestCase(
    val testCaseId: String,
    val position: Int,
    val type: TestcaseType,
    val status: TestCaseResultStatus,
    val executionTimeMs: Long?,
    val memoryUsageBytes: Long?,
    val actualOutput: String?,
    val errorMessage: String?,
  )

  companion object {

    /** Share of the test cases passed, from 0 to 100. Null until the evaluation completes. */
    fun percentageOf(evaluation: Evaluation): Double? {
      val results = evaluation.testCaseResults

      return when {
        evaluation.status != EvaluationStatus.COMPLETED -> null
        results.isEmpty() -> 0.0
        else -> results.count { it.status == TestCaseResultStatus.PASSED } * 100.0 / results.size
      }
    }

    /** [showsScore] false leaves [percentage] null: a student of an assessment that hides the score. */
    fun fromEvaluation(evaluation: Evaluation, isFaculty: Boolean, showsScore: Boolean = true): GetSubmissionResultResponse {
      val results = evaluation.testCaseResults
      val passedCount = results.count { it.status == TestCaseResultStatus.PASSED }
      val percentage = if (showsScore) percentageOf(evaluation) else null

      return GetSubmissionResultResponse(
        questionId = evaluation.questionId,
        evaluationId = evaluation.id!!,
        submissionId = evaluation.submissionId,
        revision = evaluation.revision,
        status = evaluation.status,
        percentage = percentage,
        passedCount = if (isFaculty) passedCount else null,
        totalCount = if (isFaculty) results.size else null,
        compilationSucceeded = if (isFaculty) evaluation.compilationSucceeded else null,
        compilationMessage = if (isFaculty) evaluation.compilationMessage else null,
        errorMessage = if (isFaculty) evaluation.errorMessage else null,
        testCases = if (isFaculty) {
          results.map {
            TestCase(
              testCaseId = it.testCaseId,
              position = it.position,
              type = it.type,
              status = it.status,
              executionTimeMs = it.executionTimeMs,
              memoryUsageBytes = it.memoryUsageBytes,
              actualOutput = it.actualOutput,
              errorMessage = it.errorMessage,
            )
          }
        } else {
          null
        },
        evaluatedAt = evaluation.updatedAt!!.toString(),
      )
    }
  }
}