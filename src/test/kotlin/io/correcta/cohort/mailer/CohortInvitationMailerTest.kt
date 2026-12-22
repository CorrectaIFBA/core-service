package io.correcta.cohort.mailer

import io.correcta.cohort.support.Fixtures
import io.correcta.core.mailer.MailerRabbitMQProperties
import io.correcta.core.mailer.SendTransactionalMailRequest
import io.correcta.core.mailer.TransactionalMailSender
import io.correcta.core.outbox.Outbox
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class CohortInvitationMailerTest {

  private val outbox = mock<Outbox>()
  private val producer = CohortInvitationMailer(TransactionalMailSender(outbox, MailerRabbitMQProperties()), "https://app.example/")

  @Test
  fun `queues the invitation e-mail`() {
    val invitation = Fixtures.invitation(expiresAt = Instant.parse("2026-03-10T15:30:00Z"))
    invitation.cohort.title = "Algoritmos"

    producer.sendCohortInvitationEmail(invitation, Fixtures.profile().copy(displayName = "Ana Souza"), "Prof. Carlos")

    val captor = argumentCaptor<Any>()
    verify(outbox).enqueue(eq("send-transactional-mail-exchange"), eq("send-transactional-mail-routing-key"), captor.capture())
    val request = assertIs<SendTransactionalMailRequest>(captor.firstValue)

    assertEquals("cohort-invitation-email-invitation-student", request.id)
    assertEquals("student@example.edu", request.to.single().email)
    assertEquals("Ana", request.to.single().name)
    assertEquals("Ana, você foi convidado para a turma Algoritmos no Correcta", request.subject)
    assertEquals("email-templates", request.template.bucket)
    assertEquals("templates/cohort-invitation/v1.html", request.template.key)
    assertEquals("estudante", request.data["role"])
    assertEquals("Prof. Carlos", request.data["inviterName"])
    assertEquals("10 de março às 12:30", request.data["expiresAt"])
    assertEquals("https://app.example/classes/invitation/cohort-1", request.data["acceptUrl"])
  }

  @Test
  fun `sends no expiration when the invitation does not expire`() {
    producer.sendCohortInvitationEmail(Fixtures.invitation(expiresAt = null), Fixtures.profile(), null)

    val captor = argumentCaptor<Any>()
    verify(outbox).enqueue(any<String>(), any<String>(), captor.capture())
    assertNull((captor.firstValue as SendTransactionalMailRequest).data["expiresAt"])
  }
}