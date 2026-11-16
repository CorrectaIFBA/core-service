package io.correcta.evaluation.entities

enum class TestCaseResultStatus {
  PENDING,
  RUNNING,
  PASSED,
  WRONG_ANSWER,
  COMPILATION_ERROR,
  RUNTIME_ERROR,
  TIME_LIMIT_EXCEEDED,
  MEMORY_LIMIT_EXCEEDED,
  INTERNAL_ERROR,
  SKIPPED,
}