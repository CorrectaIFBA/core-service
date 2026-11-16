package io.correcta.evaluation.service

import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import io.correcta.assessment.api.AssessmentApi
import io.correcta.core.outbox.Outbox
import io.correcta.evaluation.config.PreviewExecutionProperties
import io.correcta.evaluation.entities.PreviewExecution
import io.correcta.evaluation.entities.PreviewExecutionStatus
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.messaging.events.models.EvaluationEvent
import jakarta.validation.Validation
import org.mockito.ArgumentMatchers.anyList
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.any
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.ValueOperations
import org.springframework.data.redis.core.script.RedisScript
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class PreviewEvaluationEventTests {

  private val objectMapper = jacksonObjectMapper()
    .registerModule(JavaTimeModule())
    .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)

  private val redis = mock(StringRedisTemplate::class.java)

  @Suppress("UNCHECKED_CAST")
  private val values = mock(ValueOperations::class.java) as ValueOperations<String, String>

  /* In-memory stand-in for the Redis value of the preview. */
  private var stored: String

  private val service = PreviewEvaluationService(
    mock(AssessmentApi::class.java),
    mock(Outbox::class.java),
    redis,
    objectMapper,
    PreviewExecutionProperties(),
    TriggerEvaluationRequestValidator(PreviewExecutionProperties(), Validation.buildDefaultValidatorFactory().validator),
  )

  init {
    val now = Instant.parse("2026-11-07T10:00:00Z")
    stored = objectMapper.writeValueAsString(
      PreviewExecution(
        id = "p1", workspaceId = "w1", assessmentId = "a1", questionId = "q1", studentProfileId = "s1",
        revision = 1, status = PreviewExecutionStatus.QUEUED, createdAt = now, updatedAt = now,
      ),
    )

    `when`(redis.opsForValue()).thenReturn(values)
    `when`(values.get("preview:execution:p1")).thenAnswer { stored }
    doAnswer {
      stored = it.getArgument(1)
      null
    }.`when`(values).set(eq("preview:execution:p1"), anyString(), any(Duration::class.java))
    `when`(redis.execute(any(RedisScript::class.java), anyList<String>(), anyString(), anyString())).thenReturn(1L)
    `when`(redis.execute(any(RedisScript::class.java), anyList<String>(), anyString())).thenReturn(1L)
  }

  private fun preview(): PreviewExecution = objectMapper.readValue(stored)

  /* Same JSON evaluation-worker publishes. */
  private fun event(sequence: Long, type: String, extra: String = ""): EvaluationEvent = objectMapper.readValue(
    """{"type":"$type","dispatcherId":"p1","dispatchingType":"PARTIAL","sequenceNumber":$sequence,"occurredAt":"2026-11-07T10:00:01Z"$extra}""",
  )

  private fun testCaseCompleted(sequence: Long, id: String, stdout: String, matched: Boolean) = event(
    sequence,
    "TEST_CASE_COMPLETED",
    ""","testcaseId":"$id","result":{"exitCode":0,"stdout":"$stdout","stderr":"","executionTimeMs":5,"memoryUsageBytes":2048,"terminationReason":"NORMAL","signalNumber":null,"outputMatched":$matched}""",
  )

  @Test
  fun `parses the worker's JSON into the matching subtype`() {
    assertIs<EvaluationEvent.TestCaseCompleted>(testCaseCompleted(1, "t1", "3", true))
  }

  @Test
  fun `applies a full run and releases the lock at the end`() {
    service.applyEvent(event(1, "EXECUTION_STARTED"))
    service.applyEvent(event(2, "COMPILATION_STARTED"))
    service.applyEvent(event(3, "COMPILATION_COMPLETED", ""","success":true,"compilerOutput":null"""))
    service.applyEvent(event(4, "TEST_CASE_STARTED", ""","testcaseId":"t1""""))
    assertEquals(TestCaseResultStatus.RUNNING, preview().testCaseResults.single().status)

    service.applyEvent(testCaseCompleted(5, "t1", "3", true))
    service.applyEvent(testCaseCompleted(6, "t2", "4", false))
    verify(redis, never()).execute(any(RedisScript::class.java), anyList<String>(), anyString())

    service.applyEvent(event(7, "EXECUTION_COMPLETED"))

    val result = preview()
    assertEquals(PreviewExecutionStatus.COMPLETED, result.status)
    assertEquals(true, result.compilationSucceeded)
    assertEquals(7, result.lastSequenceNumber)
    assertEquals(listOf("t1" to TestCaseResultStatus.PASSED, "t2" to TestCaseResultStatus.WRONG_ANSWER), result.testCaseResults.map { it.testCaseId to it.status })
    verify(redis).execute(any(RedisScript::class.java), eq(listOf("lock:preview:execution:workspace:w1")), eq("p1"))
  }

  @Test
  fun `keeps an ended preview and its pointer for the retained ttl`() {
    service.applyEvent(event(1, "EXECUTION_STARTED"))
    service.applyEvent(event(2, "EXECUTION_COMPLETED"))

    val retained = PreviewExecutionProperties().retainedTtl
    verify(values).set(eq("preview:execution:p1"), anyString(), eq(retained))
    verify(redis).execute(
      any(RedisScript::class.java),
      eq(listOf("preview:latest:workspace:w1")),
      eq("p1"),
      eq(retained.toMillis().toString()),
    )
  }

  @Test
  fun `skips repeated and older events`() {
    service.applyEvent(event(1, "EXECUTION_STARTED"))
    service.applyEvent(event(2, "EXECUTION_FAILED", ""","errorMessage":"boom""""))
    service.applyEvent(event(2, "EXECUTION_COMPLETED"))
    service.applyEvent(event(1, "EXECUTION_STARTED"))

    val result = preview()
    assertEquals(PreviewExecutionStatus.FAILED, result.status)
    assertEquals("boom", result.errorMessage)
  }
}