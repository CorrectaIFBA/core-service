package io.correcta.core.mailer

import io.correcta.core.outbox.Outbox
import org.springframework.stereotype.Component

/** Queues [SendTransactionalMailRequest]s for the `transactional-mail-sender` service. */
@Component
class TransactionalMailSender(
  val outbox: Outbox,
  val mailerRabbitMQProperties: MailerRabbitMQProperties,
) {

  /**
   * Stores [request] in the outbox, in the caller's transaction. It reaches RabbitMQ after the commit and is retried
   * until the broker confirms it, for example while the mailer has not declared its exchange yet.
   */
  fun send(request: SendTransactionalMailRequest) {
    outbox.enqueue(
      mailerRabbitMQProperties.exchange,
      mailerRabbitMQProperties.routingKey,
      request,
    )
  }
}