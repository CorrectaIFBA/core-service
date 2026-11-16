package io.correcta.evaluation.entities

import java.time.Instant

data class PreviewExecutionTestCaseResult(
  val id: String,
  val testCaseId: String,
  val status: TestCaseResultStatus,
  val executionTimeMs: Long?,
  val memoryUsageBytes: Long?,
  val actualOutput: String?,
  val errorMessage: String?,
  val createdAt: Instant,
  val updatedAt: Instant,
)