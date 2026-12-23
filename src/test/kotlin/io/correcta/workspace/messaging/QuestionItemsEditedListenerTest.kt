package io.correcta.workspace.messaging

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.correcta.workspace.service.ReevaluationService
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.springframework.amqp.core.Message

class QuestionItemsEditedListenerTest {

  private val reevaluationService = mock(ReevaluationService::class.java)
  private val listener = QuestionItemsEditedListener(reevaluationService, jacksonObjectMapper())

  @Test
  fun `asks for the submissions of the edited question to be evaluated again`() {
    listener.onQuestionItemsEdited(Message("""{"assessmentId":"a1","questionId":"q1","testcaseIds":["t1"],"criteriaEdited":false}""".toByteArray()))

    verify(reevaluationService).reevaluateQuestion("a1", "q1", setOf("t1"), false)
  }
}