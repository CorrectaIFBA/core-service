package io.correcta.evaluation.messaging.events.models

data class TestCaseExecutionResult(
  val exitCode: Int?,
  val stdout: String,
  val stderr: String,
  val executionTimeMs: Long,
  val memoryUsageBytes: Long,
  val terminationReason: TestCaseTerminationReason?,
  val signalNumber: Int?,
  val outputMatched: Boolean?,
)