package io.correcta.evaluation.messaging.evaluation.models

import io.correcta.assessment.api.AssessmentCriterionView

class DispatchLLMGatewayRequest(
  val dispatcherId: String, // submission id

  val statement: String,

  val harness: String,
  val sourceCode: String,
  val language: String,

  val criteria: List<AssessmentCriterionView>,
)