package io.correcta.evaluation.entities

import io.correcta.evaluation.models.enums.TestcaseType

data class PreviewExecutionTestCase(
  val id: String,
  val position: Int,
  val type: TestcaseType,
)