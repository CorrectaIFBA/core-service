package io.correcta.evaluation.messaging.evaluation

import org.springframework.amqp.core.FanoutExchange
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class CancelMessagingConfig {

  @Bean
  fun cancelExchange(): FanoutExchange = FanoutExchange(CancelMessaging.EXCHANGE, true, false)
}