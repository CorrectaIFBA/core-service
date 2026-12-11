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
  const val DISPATCH_LLM_GATEWAY_KEY = "evaluation.dispatch-llm-gateway"

  const val TRIGGER_EVALUATION_QUEUE = "evaluation-orchestrator.evaluation-trigger"
  const val DISPATCH_RUNNER_QUEUE = "evaluation-runner.evaluation-dispatch-runner"
  const val DISPATCH_LLM_GATEWAY_QUEUE = "evaluation-llm-gateway.evaluation-dispatch-llm-gateway"

  /*
   * Events of every dispatch, published by evaluation-worker and applied here.
   * One active consumer at a time (x-single-active-consumer), so events are
   * applied in publish order even with several core-service replicas.
   * evaluation-worker declares the same queue (DispatchMessaging); keep both identical.
   */
  const val EVALUATION_EVENTS_KEY = "evaluation.events"
  const val EVALUATION_EVENTS_QUEUE = "evaluation-orchestrator.evaluation-events"
}