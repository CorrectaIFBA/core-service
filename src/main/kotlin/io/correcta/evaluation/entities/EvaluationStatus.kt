package io.correcta.evaluation.entities

enum class EvaluationStatus {
  QUEUED,
  RUNNING,
  AWAITING_REVIEW,
  COMPLETED,
  FAILED,
  CANCELLED,
  SKIPPED,
}