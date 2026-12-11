package io.correcta.evaluation.api.messaging

/** The two independent parts of a FINAL evaluation. */
enum class EvaluationPart {
  /** Compilation and test cases, run by evaluation-worker. */
  TEST_CASES,

  /** Criteria rated by the LLM gateway. */
  CRITERIA,
}