package io.correcta.assessment.service

import io.correcta.assessment.api.messaging.QuestionItemsDeletedMessage
import io.correcta.assessment.api.messaging.QuestionItemsEditedMessage
import io.correcta.assessment.api.messaging.QuestionMessaging
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.assessment.support.mock
import io.correcta.assessment.support.whenever
import io.correcta.core.outbox.Outbox
import org.junit.jupiter.api.Test
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions

class QuestionChangeAnnouncerTest {

  private val sessionRepository = mock<AssessmentSessionRepository>()
  private val outbox = mock<Outbox>()
  private val announcer = QuestionChangeAnnouncer(sessionRepository, outbox)

  @Test
  fun `says nothing before any student starts`() {
    announcer.testcasesEdited("a", "q", listOf("t"))
    announcer.criteriaDeleted("a", "q", listOf("c"))

    verifyNoInteractions(outbox)
  }

  @Test
  fun `queues each change once students started`() {
    whenever(sessionRepository.existsByAssessmentId("a")).thenReturn(true)

    announcer.testcasesEdited("a", "q", emptyList())
    announcer.testcasesEdited("a", "q", listOf("t"))
    announcer.criteriaEdited("a", "q")
    announcer.testcasesDeleted("a", "q", listOf("t"))
    announcer.criteriaDeleted("a", "q", listOf("c"))

    verify(outbox).enqueue(QuestionMessaging.EXCHANGE, "question.items-edited", QuestionItemsEditedMessage("a", "q", testcaseIds = setOf("t")))
    verify(outbox).enqueue(QuestionMessaging.EXCHANGE, "question.items-edited", QuestionItemsEditedMessage("a", "q", criteriaEdited = true))
    verify(outbox).enqueue(QuestionMessaging.EXCHANGE, "question.items-deleted", QuestionItemsDeletedMessage("a", "q", testcaseIds = setOf("t")))
    verify(outbox).enqueue(QuestionMessaging.EXCHANGE, "question.items-deleted", QuestionItemsDeletedMessage("a", "q", criterionIds = setOf("c")))
    verifyNoMoreInteractions(outbox)
  }
}