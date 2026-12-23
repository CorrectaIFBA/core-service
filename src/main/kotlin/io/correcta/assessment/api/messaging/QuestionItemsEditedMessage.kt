package io.correcta.assessment.api.messaging

/** Body of `question.items-edited`, published by assessment and consumed by workspace. */
data class QuestionItemsEditedMessage(
  val assessmentId: String,
  val questionId: String,
  val testcaseIds: Set<String> = emptySet(),
  /** The LLM rates every criterion of the question together, so which ones changed does not matter. */
  val criteriaEdited: Boolean = false,
)