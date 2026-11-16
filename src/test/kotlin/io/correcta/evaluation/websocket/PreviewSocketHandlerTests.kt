package io.correcta.evaluation.websocket

import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.correcta.evaluation.entities.PreviewExecution
import io.correcta.evaluation.entities.PreviewExecutionStatus
import io.correcta.evaluation.entities.PreviewExecutionTestCase
import io.correcta.evaluation.entities.PreviewExecutionTestCaseResult
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.models.enums.TestcaseType
import io.correcta.evaluation.service.PreviewEvaluationService
import org.mockito.Mockito.any
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PreviewSocketHandlerTests {

  private val objectMapper = jacksonObjectMapper().registerModule(JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
  private val service = mock(PreviewEvaluationService::class.java)
  private val handler = PreviewSocketHandler(service, objectMapper)
  private val now = Instant.parse("2026-11-07T10:00:00Z")

  private fun preview(student: String = "s1", status: PreviewExecutionStatus = PreviewExecutionStatus.RUNNING) = PreviewExecution(
    id = "p1", workspaceId = "w1", assessmentId = "a1", questionId = "q1", studentProfileId = student, revision = 2,
    testCases = listOf(
      PreviewExecutionTestCase("t1", 1, TestcaseType.PUBLIC),
      PreviewExecutionTestCase("t2", 2, TestcaseType.PRIVATE),
      PreviewExecutionTestCase("t3", 3, TestcaseType.PUBLIC),
    ),
    testCaseResults = mutableListOf(
      result("t1", TestCaseResultStatus.PASSED, "3"),
      result("t2", TestCaseResultStatus.WRONG_ANSWER, "secret"),
    ),
    status = status, createdAt = now, updatedAt = now,
  )

  private fun result(id: String, status: TestCaseResultStatus, output: String) = PreviewExecutionTestCaseResult(
    id = "r-$id", testCaseId = id, status = status, executionTimeMs = 1, memoryUsageBytes = 1,
    actualOutput = output, errorMessage = "err-$id", createdAt = now, updatedAt = now,
  )

  /* Records what the handler sends. */
  private class RecordingSession(profileId: String) {
    val sent = mutableListOf<String>()
    val session: WebSocketSession = mock(WebSocketSession::class.java).also { session ->
      val attributes = mutableMapOf<String, Any>(
        PreviewHandshakeInterceptor.PROFILE_ID to profileId,
        PreviewHandshakeInterceptor.WORKSPACE_ID to "w1",
      )
      `when`(session.attributes).thenReturn(attributes)
      `when`(session.isOpen).thenReturn(true)
      `when`(session.id).thenReturn("session-$profileId")
      doAnswer {
        sent += (it.getArgument<TextMessage>(0)).payload
        null
      }.`when`(session).sendMessage(any())
    }
  }

  @Test
  fun `sends the latest preview on connect and redacts private test cases`() {
    `when`(service.findLatestPreviewExecution("w1")).thenReturn(preview())
    val session = RecordingSession("s1")

    handler.afterConnectionEstablished(session.session)

    val frame = objectMapper.readTree(session.sent.single())
    val cases = frame["execution"]["testCases"]
    assertEquals("PREVIEW_EXECUTION", frame["type"].asText())
    assertEquals("3", cases[0]["actualOutput"].asText())
    assertEquals("WRONG_ANSWER", cases[1]["status"].asText())
    assertEquals(true, cases[1]["actualOutput"].isNull)
    assertEquals(true, cases[1]["errorMessage"].isNull)
    assertEquals("PENDING", cases[2]["status"].asText())
    assertFalse(session.sent.single().contains("secret"))
  }

  @Test
  fun `never sends another student's preview`() {
    `when`(service.findLatestPreviewExecution("w1")).thenReturn(preview(student = "other"))
    val owner = RecordingSession("s1")

    handler.afterConnectionEstablished(owner.session)
    handler.broadcast(preview(student = "other"))

    assertEquals(1, owner.sent.size)
    assertNull(objectMapper.readTree(owner.sent.single())["execution"].takeUnless { it.isNull })
  }

  @Test
  fun `broadcasts updates to the owner and marks unreached cases skipped once ended`() {
    val session = RecordingSession("s1")
    handler.afterConnectionEstablished(session.session)

    handler.broadcast(preview(status = PreviewExecutionStatus.COMPLETED))

    assertEquals(2, session.sent.size)
    assertContains(session.sent.last(), "\"status\":\"COMPLETED\"")
    assertEquals("SKIPPED", objectMapper.readTree(session.sent.last())["execution"]["testCases"][2]["status"].asText())
  }
}