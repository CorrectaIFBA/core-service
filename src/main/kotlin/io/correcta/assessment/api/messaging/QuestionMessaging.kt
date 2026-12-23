package io.correcta.assessment.api.messaging

/**
 * Changes to the test cases and criteria of a question that students may already have submitted.
 *
 *   question.items-edited   assessment -> workspace
 *                           Run the edited test cases, or the LLM evaluation, again on the submissions.
 *   question.items-deleted  assessment -> evaluation
 *                           Remove the results of the deleted test cases and criteria.
 *
 * A message that keeps failing after the listener's retries goes to <queue>.dlq.
 */
object QuestionMessaging {
  const val EXCHANGE = "correcta.assessment-questions"
  const val DEAD_LETTER_EXCHANGE = "correcta.assessment-questions.dlx"

  const val ITEMS_EDITED_KEY = "question.items-edited"
  const val ITEMS_DELETED_KEY = "question.items-deleted"

  const val ITEMS_EDITED_QUEUE = "workspace.question-items-edited"
  const val ITEMS_DELETED_QUEUE = "evaluation.question-items-deleted"
}