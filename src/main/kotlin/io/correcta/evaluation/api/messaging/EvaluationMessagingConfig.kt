package io.correcta.evaluation.api.messaging

import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.Declarable
import org.springframework.amqp.core.Declarables
import org.springframework.amqp.core.DirectExchange
import org.springframework.amqp.core.QueueBuilder
import org.springframework.amqp.core.TopicExchange
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class EvaluationMessagingConfig {

  @Bean
  fun evaluationMessagingTopology(): Declarables {
    val exchange = TopicExchange(EvaluationMessaging.EXCHANGE, true, false)
    val deadLetters = DirectExchange(EvaluationMessaging.DEAD_LETTER_EXCHANGE, true, false)
    val declarables = mutableListOf<Declarable>(exchange, deadLetters)

    listOf(
      Triple(EvaluationMessaging.TRIGGER_EVALUATION_QUEUE, EvaluationMessaging.TRIGGER_EVALUATION_KEY, false),
      Triple(EvaluationMessaging.DISPATCH_RUNNER_QUEUE, EvaluationMessaging.DISPATCH_RUNNER_KEY, false),
      Triple(EvaluationMessaging.DISPATCH_LLM_GATEWAY_QUEUE, EvaluationMessaging.DISPATCH_LLM_GATEWAY_KEY, false),
      Triple(EvaluationMessaging.EVALUATION_EVENTS_QUEUE, EvaluationMessaging.EVALUATION_EVENTS_KEY, true),
    ).forEach { (name, routingKey, singleActiveConsumer) ->
      val queue = QueueBuilder.durable(name)
        .deadLetterExchange(EvaluationMessaging.DEAD_LETTER_EXCHANGE)
        .deadLetterRoutingKey(name)
        .apply { if (singleActiveConsumer) singleActiveConsumer() }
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