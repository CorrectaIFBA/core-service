package io.correcta.evaluation.service

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.correcta.core.exceptions.NotFoundException
import io.correcta.evaluation.entities.PreviewExecution
import io.correcta.evaluation.entities.PreviewExecutionStatus
import io.correcta.evaluation.messaging.evaluation.CancelMessaging
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.amqp.core.Message
import org.springframework.amqp.rabbit.core.RabbitTemplate
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PreviewCancelServiceTests {

  private val previews = mock(PreviewEvaluationService::class.java)
  private val rabbit = mock(RabbitTemplate::class.java)
  private val service = PreviewCancelService(previews, rabbit, jacksonObjectMapper())

  private fun stored(status: PreviewExecutionStatus) {
    val now = Instant.now()
    `when`(previews.findPreviewExecution("p1")).thenReturn(
      PreviewExecution(
        id = "p1", workspaceId = "w1", assessmentId = "a1", questionId = "q1", studentProfileId = "s1",
        revision = 1, status = status, createdAt = now, updatedAt = now,
      ),
    )
  }

  @Test
  fun `fans out the cancel of a running preview`() {
    stored(PreviewExecutionStatus.RUNNING)

    service.cancel("p1", "s1")

    val message = ArgumentCaptor.forClass(Message::class.java)
    verify(rabbit).send(org.mockito.ArgumentMatchers.eq(CancelMessaging.EXCHANGE), org.mockito.ArgumentMatchers.eq(""), message.capture())
    assertEquals("""{"dispatcherId":"p1"}""", String(message.value.body))
  }

  @Test
  fun `leaves an ended preview alone`() {
    stored(PreviewExecutionStatus.COMPLETED)

    service.cancel("p1", "s1")

    verify(rabbit, never()).send(anyString(), anyString(), any(Message::class.java))
  }

  @Test
  fun `hides another student's preview`() {
    stored(PreviewExecutionStatus.RUNNING)

    assertFailsWith<NotFoundException> { service.cancel("p1", "intruder") }
    verify(rabbit, never()).send(anyString(), anyString(), any(Message::class.java))
  }
}