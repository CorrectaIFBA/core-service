package io.correcta.assessment.api.messaging

/** Body of `question.items-deleted`, published by assessment and consumed by evaluation. */
data class QuestionItemsDeletedMessage(
  val assessmentId: String,
  val questionId: String,
  val testcaseIds: Set<String> = emptySet(),
  val criterionIds: Set<String> = emptySet(),
)