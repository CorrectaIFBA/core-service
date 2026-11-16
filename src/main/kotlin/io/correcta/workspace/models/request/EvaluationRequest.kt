package io.correcta.workspace.models.request

import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest

/** An evaluation to request from evaluation-orchestrator: either a partial run or a final one. */
sealed interface EvaluationRequest {
  /** Builds the message sent to evaluation-orchestrator. */
  fun toPayload(): TriggerEvaluationRequest
}