package io.correcta.evaluation.config

import com.fasterxml.jackson.databind.ObjectMapper
import io.correcta.evaluation.models.response.GetEvaluationResponse
import io.correcta.evaluation.service.EvaluationService
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.cache.annotation.CachingConfigurer
import org.springframework.cache.annotation.EnableCaching
import org.springframework.cache.interceptor.CacheErrorHandler
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.cache.RedisCacheConfiguration
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair
import java.time.Duration

@Configuration
@EnableCaching
class CacheConfig {

  @Bean
  @ConditionalOnProperty("spring.cache.type", havingValue = "redis")
  fun redisCacheCustomizer(
    objectMapper: ObjectMapper,
    @Value("\${cache.evaluations-ttl}") ttl: Duration,
  ) = RedisCacheManagerBuilderCustomizer { builder ->
    val serializer = Jackson2JsonRedisSerializer(objectMapper, GetEvaluationResponse::class.java)
    builder.withCacheConfiguration(
      EvaluationService.EVALUATIONS_CACHE,
      RedisCacheConfiguration.defaultCacheConfig()
        .entryTtl(ttl)
        .disableCachingNullValues()
        .prefixCacheNameWith("evaluation-orchestrator:")
        .serializeValuesWith(SerializationPair.fromSerializer(serializer)),
    )
  }

  /** Redis outage degrades to a cache miss instead of failing the request. */
  @Bean
  fun cachingConfigurer(): CachingConfigurer = object : CachingConfigurer {
    override fun errorHandler(): CacheErrorHandler = LoggingCacheErrorHandler()
  }
}