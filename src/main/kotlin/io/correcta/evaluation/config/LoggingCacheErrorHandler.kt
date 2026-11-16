package io.correcta.evaluation.config

import org.springframework.cache.interceptor.CacheErrorHandler

internal class LoggingCacheErrorHandler : CacheErrorHandler {
  private val log = org.slf4j.LoggerFactory.getLogger(javaClass)
  override fun handleCacheGetError(e: RuntimeException, cache: org.springframework.cache.Cache, key: Any) = log.warn("Cache get failed: {}", e.message)

  override fun handleCachePutError(
    e: RuntimeException,
    cache: org.springframework.cache.Cache,
    key: Any,
    value: Any?,
  ) = log.warn("Cache put failed: {}", e.message)

  override fun handleCacheEvictError(e: RuntimeException, cache: org.springframework.cache.Cache, key: Any) = log.warn("Cache evict failed: {}", e.message)

  override fun handleCacheClearError(e: RuntimeException, cache: org.springframework.cache.Cache) = log.warn("Cache clear failed: {}", e.message)
}