package io.correcta.core.mailer

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.amqp.AmqpException
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.transaction.support.TransactionSynchronizationManager

class TransactionalMailSenderTest {

  private val rabbitTemplate = mock<RabbitTemplate>()
  private val sender = TransactionalMailSender(rabbitTemplate, MailerRabbitMQProperties("exchange", "key"))
  private val request = SendTransactionalMailRequest(
    id = "mail-1",
    to = listOf(RecipientRef(email = "a@b.c", name = "A")),
    subject = "Assunto",
    template = TemplateRef(bucket = "email-templates", key = "templates/x/v1.html"),
    data = emptyMap(),
  )

  @AfterEach
  fun clearSynchronization() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization()
  }

  @Test
  fun `send publishes now and propagates broker failures`() {
    sender.send(request)
    verify(rabbitTemplate).convertAndSend("exchange", "key", request)

    whenever(rabbitTemplate.convertAndSend(any<String>(), any<String>(), any<Any>())).doThrow(mock<AmqpException>())
    assertThrows<AmqpException> { sender.send(request) }
  }

  @Test
  fun `send after commit waits for the commit and swallows broker failures`() {
    TransactionSynchronizationManager.initSynchronization()
    sender.sendAfterCommit(request)
    verify(rabbitTemplate, never()).convertAndSend(any<String>(), any<String>(), any<Any>())

    whenever(rabbitTemplate.convertAndSend(any<String>(), any<String>(), any<Any>())).doThrow(mock<AmqpException>())
    assertDoesNotThrow { TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() } }
    verify(rabbitTemplate).convertAndSend("exchange", "key", request)
  }
}