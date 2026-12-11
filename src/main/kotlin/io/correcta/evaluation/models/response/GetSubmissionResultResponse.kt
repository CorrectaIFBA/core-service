package io.correcta.evaluation.models.response

import io.correcta.evaluation.entities.CriterionEvidenceType
import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.models.enums.TestcaseType
import java.math.BigDecimal

/**
 * Final evaluation of the latest submission of one question.
 *
 * Students get only [status] and [percentage], and the percentage only when the assessment lets them see their score.
 * Faculty also get the counts, the compilation outcome, every test case result, the status of each part
 * (test cases and criteria) and every criterion result; those fields are null for students.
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
  /** Status of the test case run alone; it can end before or after the criteria. */
  val testCaseEvaluationStatus: EvaluationStatus?,
  /** SKIPPED when the LLM evaluation did not run. */
  val criteriaEvaluationStatus: EvaluationStatus?,
  /** Why the LLM gateway could not rate the criteria; set when [criteriaEvaluationStatus] is FAILED. */
  val criteriaErrorMessage: String?,
  val criteria: List<Criterion>?,
  val evaluatedAt: String,
) {

  data class Criterion(
    val criterionId: String,
    /** Title, description and weight as they were when the submission was evaluated. */
    val title: String,
    val description: String,
    val weight: Double,
    /** From 0.00 to 1.00. Null until the LLM gateway rates the criterion. */
    val rating: BigDecimal?,
    /** Empty until the LLM gateway rates the criterion. */
    val evidences: List<Evidence>,
    val completedAt: String?,
  )

  data class Evidence(
    val type: CriterionEvidenceType,
    /** Effect on the rating, from -1.00 to 1.00. */
    val impact: BigDecimal,
    val comment: String,
    val positions: List<Position>,
  )

  /** Lines and columns start at 1. Columns are null for a whole-line range. */
  data class Position(
    val startLine: Int,
    val startColumn: Int?,
    val endLine: Int,
    val endColumn: Int?,
  )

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
        testCaseEvaluationStatus = if (isFaculty) evaluation.testCaseEvaluationStatus else null,
        criteriaEvaluationStatus = if (isFaculty) evaluation.criteriaEvaluationStatus else null,
        criteriaErrorMessage = if (isFaculty) evaluation.criteriaErrorMessage else null,
        criteria = if (isFaculty) {
          evaluation.criterionResults.map {
            Criterion(
              criterionId = it.criterionId,
              title = it.title,
              description = it.description,
              weight = it.weight,
              rating = it.rating,
              evidences = it.evidences.map { evidence ->
                Evidence(type = evidence.type, impact = evidence.impact, comment = evidence.comment, positions = evidence.positions.map { Position(it.startLine, it.startColumn, it.endLine, it.endColumn) })
              },
              completedAt = it.completedAt?.toString(),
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