package io.correcta.core.mailer

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.amqp.AmqpException
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/** Publishes [SendTransactionalMailRequest]s to the `transactional-mail-sender` queue. */
@Component
class TransactionalMailSender(
  val rabbitTemplate: RabbitTemplate,
  val mailerRabbitMQProperties: MailerRabbitMQProperties,
) {

  private val log: Logger = LoggerFactory.getLogger(TransactionalMailSender::class.java)

  /** Publishes [request] now. A broker failure propagates to the caller. */
  fun send(request: SendTransactionalMailRequest) {
    rabbitTemplate.convertAndSend(
      mailerRabbitMQProperties.exchange,
      mailerRabbitMQProperties.routingKey,
      request,
    )
  }

  /**
   * Publishes [request] only after the current transaction commits. A broker failure is logged and does not fail the
   * request. Needs an active transaction.
   */
  fun sendAfterCommit(request: SendTransactionalMailRequest) {
    TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
      override fun afterCommit() {
        try {
          send(request)
        } catch (exception: AmqpException) {
          log.error("Could not queue the e-mail {}", request.id, exception)
        }
      }
    })
  }
}