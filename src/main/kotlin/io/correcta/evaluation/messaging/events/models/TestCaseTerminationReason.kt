package io.correcta.evaluation.messaging.events.models

enum class TestCaseTerminationReason {
  NORMAL,
  TIME_LIMIT_EXCEEDED,
  MEMORY_LIMIT_EXCEEDED,
  OUTPUT_LIMIT_EXCEEDED,
  SIGNAL_TERMINATED,
  INTERNAL_ERROR,
}