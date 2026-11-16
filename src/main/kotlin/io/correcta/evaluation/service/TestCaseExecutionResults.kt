package io.correcta.evaluation.service

import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.messaging.events.models.TestCaseExecutionResult
import io.correcta.evaluation.messaging.events.models.TestCaseTerminationReason

/* How the runner's result of one test case reads, shared by preview and final evaluations. */

internal fun TestCaseExecutionResult.toStatus(): TestCaseResultStatus = when (terminationReason) {
  TestCaseTerminationReason.TIME_LIMIT_EXCEEDED -> TestCaseResultStatus.TIME_LIMIT_EXCEEDED
  TestCaseTerminationReason.MEMORY_LIMIT_EXCEEDED -> TestCaseResultStatus.MEMORY_LIMIT_EXCEEDED
  TestCaseTerminationReason.OUTPUT_LIMIT_EXCEEDED,
  TestCaseTerminationReason.SIGNAL_TERMINATED,
  -> TestCaseResultStatus.RUNTIME_ERROR
  TestCaseTerminationReason.INTERNAL_ERROR, null -> TestCaseResultStatus.INTERNAL_ERROR
  TestCaseTerminationReason.NORMAL -> when {
    exitCode != 0 -> TestCaseResultStatus.RUNTIME_ERROR
    outputMatched == false -> TestCaseResultStatus.WRONG_ANSWER
    else -> TestCaseResultStatus.PASSED
  }
}

internal fun TestCaseExecutionResult.errorMessage(): String? = when (terminationReason) {
  TestCaseTerminationReason.OUTPUT_LIMIT_EXCEEDED -> "Output limit exceeded."
  TestCaseTerminationReason.SIGNAL_TERMINATED -> "Terminated by signal ${signalNumber ?: "unknown"}."
  TestCaseTerminationReason.NORMAL -> if (exitCode != 0) "Exited with code $exitCode." else null
  else -> null
}?.let { reason -> if (stderr.isBlank()) reason else "$reason\n$stderr" }
  ?: stderr.ifBlank { null }