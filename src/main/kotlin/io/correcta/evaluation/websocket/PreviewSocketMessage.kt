package io.correcta.evaluation.websocket

data class PreviewSocketMessage(
  val type: String = "PREVIEW_EXECUTION",
  val execution: PreviewExecutionView?,
)