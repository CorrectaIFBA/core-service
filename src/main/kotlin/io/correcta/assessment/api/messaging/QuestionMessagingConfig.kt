package io.correcta.assessment.api.messaging

import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.Declarable
import org.springframework.amqp.core.Declarables
import org.springframework.amqp.core.DirectExchange
import org.springframework.amqp.core.QueueBuilder
import org.springframework.amqp.core.TopicExchange
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** Declares the exchanges, queues and dead-letter queues of [QuestionMessaging]. */
@Configuration
class QuestionMessagingConfig {

  /** Each queue is bound to [QuestionMessaging.EXCHANGE] and dead-letters to `<queue>.dlq`. */
  @Bean
  fun questionMessagingTopology(): Declarables {
    val exchange = TopicExchange(QuestionMessaging.EXCHANGE, true, false)
    val deadLetters = DirectExchange(QuestionMessaging.DEAD_LETTER_EXCHANGE, true, false)
    val declarables = mutableListOf<Declarable>(exchange, deadLetters)

    listOf(
      QuestionMessaging.ITEMS_EDITED_QUEUE to QuestionMessaging.ITEMS_EDITED_KEY,
      QuestionMessaging.ITEMS_DELETED_QUEUE to QuestionMessaging.ITEMS_DELETED_KEY,
    ).forEach { (name, routingKey) ->
      val queue = QueueBuilder.durable(name)
        .deadLetterExchange(QuestionMessaging.DEAD_LETTER_EXCHANGE)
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