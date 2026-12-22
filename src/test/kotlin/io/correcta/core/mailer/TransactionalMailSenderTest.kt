package io.correcta.core.mailer

import io.correcta.core.outbox.Outbox
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class TransactionalMailSenderTest {

  private val outbox = mock<Outbox>()
  private val sender = TransactionalMailSender(outbox, MailerRabbitMQProperties("exchange", "key"))

  @Test
  fun `send stores the request in the outbox`() {
    val request = SendTransactionalMailRequest(
      id = "mail-1",
      to = listOf(RecipientRef(email = "a@b.c", name = "A")),
      subject = "Assunto",
      template = TemplateRef(bucket = "email-templates", key = "templates/x/v1.html"),
      data = emptyMap(),
    )

    sender.send(request)

    verify(outbox).enqueue("exchange", "key", request)
  }
}