package io.correcta.evaluation.websocket

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import io.correcta.evaluation.entities.PreviewExecution
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.task.SimpleAsyncTaskExecutor
import org.springframework.data.redis.connection.RedisConnectionFactory
import org.springframework.data.redis.listener.ChannelTopic
import org.springframework.data.redis.listener.RedisMessageListenerContainer

@Configuration
class PreviewExecutionUpdates {

  @Bean
  @ConditionalOnProperty("evaluation.websocket.redis-listener-enabled", havingValue = "true", matchIfMissing = true)
  fun previewExecutionListenerContainer(
    connectionFactory: RedisConnectionFactory,
    handler: PreviewSocketHandler,
    objectMapper: ObjectMapper,
  ): RedisMessageListenerContainer = RedisMessageListenerContainer().apply {
    setConnectionFactory(connectionFactory)
    setTaskExecutor(SimpleAsyncTaskExecutor("preview-updates-").apply { concurrencyLimit = 1 })
    addMessageListener({ message, _ ->
      runCatching { objectMapper.readValue<PreviewExecution>(message.body) }
        .onSuccess(handler::broadcast)
        .onFailure { log.warn("Skipping an invalid preview update.", it) }
    }, ChannelTopic(CHANNEL))
  }

  companion object {
    const val CHANNEL = "preview:execution:updates"
    private val log = LoggerFactory.getLogger(PreviewExecutionUpdates::class.java)
  }
}