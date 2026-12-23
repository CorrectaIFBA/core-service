package io.correcta.assessment.service

import io.correcta.assessment.api.messaging.QuestionItemsDeletedMessage
import io.correcta.assessment.api.messaging.QuestionItemsEditedMessage
import io.correcta.assessment.api.messaging.QuestionMessaging
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.core.outbox.Outbox
import org.springframework.stereotype.Component

/**
 * Tells the other modules, through the outbox, which test cases and criteria of a question changed, so the results of
 * the submissions follow. Silent while no student started the assessment: there is no submission to update.
 * Must be called inside a transaction.
 */
@Component
class QuestionChangeAnnouncer(
  val assessmentSessionRepository: AssessmentSessionRepository,
  val outbox: Outbox,
) {

  fun testcasesEdited(assessmentId: String, questionId: String, testcaseIds: Collection<String>) {
    if (testcaseIds.isEmpty()) return

    announce(assessmentId, QuestionMessaging.ITEMS_EDITED_KEY, QuestionItemsEditedMessage(assessmentId, questionId, testcaseIds = testcaseIds.toSet()))
  }

  fun testcasesDeleted(assessmentId: String, questionId: String, testcaseIds: Collection<String>) {
    announce(assessmentId, QuestionMessaging.ITEMS_DELETED_KEY, QuestionItemsDeletedMessage(assessmentId, questionId, testcaseIds = testcaseIds.toSet()))
  }

  fun criteriaEdited(assessmentId: String, questionId: String) {
    announce(assessmentId, QuestionMessaging.ITEMS_EDITED_KEY, QuestionItemsEditedMessage(assessmentId, questionId, criteriaEdited = true))
  }

  fun criteriaDeleted(assessmentId: String, questionId: String, criterionIds: Collection<String>) {
    announce(assessmentId, QuestionMessaging.ITEMS_DELETED_KEY, QuestionItemsDeletedMessage(assessmentId, questionId, criterionIds = criterionIds.toSet()))
  }

  private fun announce(assessmentId: String, routingKey: String, message: Any) {
    if (!assessmentSessionRepository.existsByAssessmentId(assessmentId)) return

    outbox.enqueue(QuestionMessaging.EXCHANGE, routingKey, message)
  }
}