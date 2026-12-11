package io.correcta.evaluation.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentQuestionView
import io.correcta.core.outbox.Outbox
import io.correcta.core.outbox.OutboxMessageRepository
import io.correcta.evaluation.api.messaging.EvaluationType
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.config.PreviewExecutionProperties
import jakarta.validation.Validation
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyList
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.contains
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.ValueOperations
import org.springframework.data.redis.core.script.RedisScript
import java.time.Clock
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertFailsWith

class PreviewEvaluationServiceTests {

  private val redis = mock(StringRedisTemplate::class.java)
  private val values = mock(ValueOperations::class.java) as ValueOperations<String, String>
  private val client = mock(AssessmentApi::class.java)
  private val outbox = Outbox(mock(OutboxMessageRepository::class.java), ObjectMapper(), Clock.systemUTC())
  private val outboxSpy = Mockito.spy(outbox)
  private val properties = PreviewExecutionProperties(lockLease = Duration.ofSeconds(90))

  private val service = PreviewEvaluationService(
    client,
    outboxSpy,
    redis,
    ObjectMapper().registerModule(JavaTimeModule()),
    properties,
    TriggerEvaluationRequestValidator(properties, Validation.buildDefaultValidatorFactory().validator),
  )

  private val request = TriggerEvaluationRequest(
    type = EvaluationType.PARTIAL,
    sourceCode = "code",
    language = "C",
    revision = 3,
    workspaceId = "w1",
    assessmentId = "a1",
    questionId = "q1",
    studentProfileId = "s1",
  )

  private val question = AssessmentQuestionView(
    id = "q1",
    assessmentId = "a1",
    statement = "",
    language = "C",
    harness = "",
    testcases = emptyList(),
    criteria = emptyList(),
  )

  init {
    `when`(redis.opsForValue()).thenReturn(values)
    `when`(client.getQuestion(anyString(), anyString(), anyString(), anyList())).thenReturn(question)
  }

  private fun lockAcquired(acquired: Boolean) {
    `when`(values.setIfAbsent(eq("lock:preview:execution:workspace:w1"), anyString(), eq(Duration.ofSeconds(90)))).thenReturn(acquired)
  }

  @Test
  fun `acquires the lock with the configured lease and without a separate expire`() {
    lockAcquired(true)

    service.execute(request)

    verify(redis, never()).expire(anyString(), any(Duration::class.java))
    verify(values).set(contains("preview:execution:"), anyString(), eq(properties.activeTtl))
  }

  @Test
  fun `ignores a second execution while the lock is held`() {
    lockAcquired(false)

    service.execute(request)

    verify(client, never()).getQuestion(anyString(), anyString(), anyString(), anyList())
    verify(outboxSpy, never()).enqueue(anyString(), anyString(), any<Any>() ?: Unit)
    verify(values, never()).set(anyString(), anyString(), any(Duration::class.java))
  }

  @Test
  fun `releases the lock when the assessment lookup fails`() {
    lockAcquired(true)
    `when`(client.getQuestion(anyString(), anyString(), anyString(), anyList())).thenThrow(IllegalStateException("down"))

    assertFailsWith<IllegalStateException> { service.execute(request) }

    verify(redis).execute(any<RedisScript<Long>>(), eq(listOf("lock:preview:execution:workspace:w1")), anyString())
    verify(values, never()).set(anyString(), anyString(), any(Duration::class.java))
  }

  @Test
  fun `marks failed and releases the lock when the outbox write fails`() {
    lockAcquired(true)
    Mockito.doThrow(IllegalStateException("db")).`when`(outboxSpy).enqueue(anyString(), anyString(), any<Any>() ?: Unit)

    assertFailsWith<IllegalStateException> { service.execute(request) }

    // QUEUED, then FAILED; only the QUEUED save moves the workspace's latest-preview pointer.
    verify(values, times(2)).set(contains("preview:execution:"), anyString(), any(Duration::class.java))
    verify(values).set(eq("preview:latest:workspace:w1"), anyString(), any(Duration::class.java))
    verify(redis).execute(any<RedisScript<Long>>(), anyList(), anyString())
  }

  @Test
  fun `release goes through the ownership script and never a plain delete`() {
    service.releaseWorkspaceLock("w1", "e1")

    verify(redis, atLeastOnce()).execute(any<RedisScript<Long>>(), eq(listOf("lock:preview:execution:workspace:w1")), eq("e1"))
    verify(redis, never()).delete(anyString())
  }

  @Test
  fun `renew passes the lease in millis and reports ownership`() {
    `when`(redis.execute(any<RedisScript<Long>>(), anyList(), eq("e1"), eq("90000"))).thenReturn(1L)
    `when`(redis.execute(any<RedisScript<Long>>(), anyList(), eq("other"), eq("90000"))).thenReturn(0L)

    kotlin.test.assertTrue(service.renewWorkspaceLock("w1", "e1"))
    kotlin.test.assertFalse(service.renewWorkspaceLock("w1", "other"))
  }
}