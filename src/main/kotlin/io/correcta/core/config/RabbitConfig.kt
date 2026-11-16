package io.correcta.core.config

import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter
import org.springframework.amqp.support.converter.MessageConverter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Shared RabbitMQ configuration.
 *
 * Spring Boot applies a single [MessageConverter] bean to the `RabbitTemplate`. The identity and cohort mailers send
 * objects with `convertAndSend` and need JSON. The outbox relays and the listeners use raw `Message` bodies, so the
 * converter does not change them.
 */
@Configuration
class RabbitConfig {

  /** Serializes AMQP messages as JSON. */
  @Bean
  fun rabbitMessageConverter(): MessageConverter = Jackson2JsonMessageConverter()
}