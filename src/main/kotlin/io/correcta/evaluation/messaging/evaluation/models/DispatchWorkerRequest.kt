package io.correcta.evaluation.messaging.evaluation.models

import io.correcta.assessment.api.AssessmentTestcaseView
import io.correcta.evaluation.api.messaging.EvaluationType

class DispatchWorkerRequest(
  val dispatcherId: String, // submission or preview execution id
  val dispatchingType: EvaluationType,

  val harness: String,
  val sourceCode: String,
  val language: String,

  val testCases: List<AssessmentTestcaseView>,
)