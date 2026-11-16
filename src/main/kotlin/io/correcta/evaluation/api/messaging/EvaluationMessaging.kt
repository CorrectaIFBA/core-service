package io.correcta.evaluation.api.messaging

/*
 * Evaluation events of evaluation-orchestrator. Every service that takes part
 * declares the whole topology (declarations are idempotent), so a message
 * published before the other side ever started is queued, not dropped.
 */
object EvaluationMessaging {
  const val EXCHANGE = "correcta.evaluations"
  const val DEAD_LETTER_EXCHANGE = "correcta.evaluations.dlx"

  const val TRIGGER_EVALUATION_KEY = "evaluation.trigger"
  const val DISPATCH_RUNNER_KEY = "evaluation.dispatch-runner"

  const val TRIGGER_EVALUATION_QUEUE = "evaluation-orchestrator.evaluation-trigger"
  const val DISPATCH_RUNNER_QUEUE = "evaluation-runner.evaluation-dispatch-runner"
}