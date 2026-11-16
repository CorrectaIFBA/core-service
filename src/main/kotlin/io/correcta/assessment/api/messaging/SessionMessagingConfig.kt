package io.correcta.assessment.api.messaging

import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.Declarable
import org.springframework.amqp.core.Declarables
import org.springframework.amqp.core.DirectExchange
import org.springframework.amqp.core.QueueBuilder
import org.springframework.amqp.core.TopicExchange
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** Declares the exchanges, queues and dead-letter queues of [SessionMessaging]. */
@Configuration
class SessionMessagingConfig {

  /** Each queue is bound to [SessionMessaging.EXCHANGE] and dead-letters to `<queue>.dlq`. */
  @Bean
  fun sessionMessagingTopology(): Declarables {
    val exchange = TopicExchange(SessionMessaging.EXCHANGE, true, false)
    val deadLetters = DirectExchange(SessionMessaging.DEAD_LETTER_EXCHANGE, true, false)
    val declarables = mutableListOf<Declarable>(exchange, deadLetters)

    listOf(
      SessionMessaging.SESSION_ENDED_QUEUE to SessionMessaging.SESSION_ENDED_KEY,
      SessionMessaging.SESSION_DELIVERED_QUEUE to SessionMessaging.SESSION_DELIVERED_KEY,
    ).forEach { (name, routingKey) ->
      val queue = QueueBuilder.durable(name)
        .deadLetterExchange(SessionMessaging.DEAD_LETTER_EXCHANGE)
        .deadLetterRoutingKey(name)
        .build()
      val deadLetterQueue = QueueBuilder.durable("$name.dlq").build()

      declarables += queue
      declarables += deadLetterQueue
      declarables += BindingBuilder.bind(queue).to(exchange).with(routingKey)
      declarables += BindingBuilder.bind(deadLetterQueue).to(deadLetters).with(name)
    }

    return Declarables(declarables)
  }
}