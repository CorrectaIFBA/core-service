package io.correcta.evaluation.websocket

import io.correcta.evaluation.entities.PreviewExecution
import io.correcta.evaluation.entities.PreviewExecutionStatus
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.models.enums.TestcaseType
import java.time.Instant

data class PreviewExecutionView(
  val id: String,
  val workspaceId: String,
  val assessmentId: String,
  val questionId: String,
  val revision: Long,
  val version: Long,
  val status: PreviewExecutionStatus,
  val compilationSucceeded: Boolean?,
  val compilationMessage: String?,
  val errorMessage: String?,
  val testCases: List<TestCase>,
  val createdAt: Instant,
  val updatedAt: Instant,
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
    fun of(preview: PreviewExecution): PreviewExecutionView {
      val results = preview.testCaseResults.associateBy { it.testCaseId }
      val ended = preview.status != PreviewExecutionStatus.QUEUED && preview.status != PreviewExecutionStatus.RUNNING

      return PreviewExecutionView(
        id = preview.id,
        workspaceId = preview.workspaceId,
        assessmentId = preview.assessmentId,
        questionId = preview.questionId,
        revision = preview.revision,
        version = preview.lastSequenceNumber ?: 0,
        status = preview.status,
        compilationSucceeded = preview.compilationSucceeded,
        compilationMessage = preview.compilationMessage,
        errorMessage = preview.errorMessage,
        testCases = preview.testCases.map { testCase ->
          val result = results[testCase.id]
          val public = testCase.type == TestcaseType.PUBLIC

          TestCase(
            testCaseId = testCase.id,
            position = testCase.position,
            type = testCase.type,
            status = result?.status ?: if (ended) TestCaseResultStatus.SKIPPED else TestCaseResultStatus.PENDING,
            executionTimeMs = result?.executionTimeMs,
            memoryUsageBytes = result?.memoryUsageBytes,
            actualOutput = if (public) result?.actualOutput else null,
            errorMessage = if (public) result?.errorMessage else null,
          )
        },
        createdAt = preview.createdAt,
        updatedAt = preview.updatedAt,
      )
    }
  }
}