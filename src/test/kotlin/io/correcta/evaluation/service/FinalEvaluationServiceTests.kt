package io.correcta.evaluation.service

import com.fasterxml.jackson.databind.ObjectMapper
import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentQuestionView
import io.correcta.assessment.api.AssessmentTestcaseView
import io.correcta.core.outbox.Outbox
import io.correcta.core.outbox.OutboxMessageRepository
import io.correcta.evaluation.api.messaging.EvaluationType
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.config.PreviewExecutionProperties
import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.entities.TestCaseResult
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.messaging.events.models.EvaluationEvent
import io.correcta.evaluation.messaging.events.models.TestCaseExecutionResult
import io.correcta.evaluation.messaging.events.models.TestCaseTerminationReason
import io.correcta.evaluation.models.enums.TestcaseType
import io.correcta.evaluation.models.response.GetSubmissionResultResponse
import io.correcta.evaluation.repositories.EvaluationRepository
import jakarta.validation.Validation
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.Clock
import java.time.Instant
import java.util.Optional
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FinalEvaluationServiceTests {

  private val assessmentApi = mock(AssessmentApi::class.java)
  private val repository = mock(EvaluationRepository::class.java)
  private val outbox = Mockito.spy(Outbox(mock(OutboxMessageRepository::class.java), ObjectMapper(), Clock.systemUTC()))
  private val properties = PreviewExecutionProperties()

  private val service = FinalEvaluationService(
    assessmentApi,
    repository,
    outbox,
    TriggerEvaluationRequestValidator(properties, Validation.buildDefaultValidatorFactory().validator),
  )

  private val request = TriggerEvaluationRequest(
    type = EvaluationType.FINAL,
    sourceCode = "code",
    language = "C",
    revision = 4,
    submissionId = "sub1",
    workspaceId = "w1",
    assessmentId = "a1",
    questionId = "q1",
    studentProfileId = "s1",
  )

  private val now = Instant.parse("2026-11-16T10:00:00Z")

  private fun testcase(id: String, position: Int, type: TestcaseType) = AssessmentTestcaseView(
    id = id,
    questionId = "q1",
    position = position,
    input = "in",
    expectedOutput = "out",
    timeLimitSeconds = 1,
    memoryLimitMB = 64,
    type = type.name,
    createdAt = now.toString(),
    updatedAt = now.toString(),
  )

  private fun evaluation(vararg testCaseIds: String) = Evaluation(
    id = "e1",
    submissionId = "sub1",
    workspaceId = "w1",
    assessmentId = "a1",
    questionId = "q1",
    studentProfileId = "s1",
    revision = 4,
    status = EvaluationStatus.QUEUED,
    createdAt = now,
    updatedAt = now,
  ).also { evaluation ->
    testCaseIds.forEachIndexed { index, id ->
      TestCaseResult(evaluation = evaluation, testCaseId = id, position = index, type = TestcaseType.PUBLIC)
    }
  }

  private fun result(matched: Boolean) = TestCaseExecutionResult(
    exitCode = 0,
    stdout = "out",
    stderr = "",
    executionTimeMs = 5,
    memoryUsageBytes = 1024,
    terminationReason = TestCaseTerminationReason.NORMAL,
    signalNumber = null,
    outputMatched = matched,
  )

  @Test
  fun `creates one pending result per test case, of every type, and dispatches the evaluation`() {
    `when`(repository.existsBySubmissionId("sub1")).thenReturn(false)
    `when`(assessmentApi.getQuestion("a1", "q1", "C", null)).thenReturn(
      AssessmentQuestionView(
        id = "q1",
        assessmentId = "a1",
        language = "C",
        harness = "",
        testcases = listOf(testcase("t2", 1, TestcaseType.EVALUATION), testcase("t1", 0, TestcaseType.PUBLIC)),
      ),
    )
    `when`(repository.saveAndFlush(any(Evaluation::class.java))).thenAnswer { invocation ->
      (invocation.arguments[0] as Evaluation).also { it.id = "e1" }
    }

    service.execute(request)

    val captor = org.mockito.ArgumentCaptor.forClass(Evaluation::class.java)
    verify(repository).saveAndFlush(captor.capture())
    assertEquals(listOf("t1", "t2"), captor.value.testCaseResults.map { it.testCaseId })
    assertEquals(TestCaseResultStatus.PENDING, captor.value.testCaseResults.first().status)
    verify(outbox).enqueue(anyString(), anyString(), any<Any>() ?: Unit)
  }

  @Test
  fun `ignores a repeated trigger for the same submission`() {
    `when`(repository.existsBySubmissionId("sub1")).thenReturn(true)

    service.execute(request)

    verify(repository, never()).saveAndFlush(any(Evaluation::class.java))
    verify(outbox, never()).enqueue(anyString(), anyString(), any<Any>() ?: Unit)
  }

  @Test
  fun `saves the test case results and completes with the share of passed cases`() {
    val evaluation = evaluation("t1", "t2")
    `when`(repository.findById("e1")).thenReturn(Optional.of(evaluation))

    service.applyEvent(EvaluationEvent.CompilationCompleted("e1", EvaluationType.FINAL, 1, now, true, ""))
    service.applyEvent(EvaluationEvent.TestCaseCompleted("e1", EvaluationType.FINAL, 2, now, "t1", result(matched = true)))
    service.applyEvent(EvaluationEvent.TestCaseCompleted("e1", EvaluationType.FINAL, 3, now, "t2", result(matched = false)))
    service.applyEvent(EvaluationEvent.ExecutionCompleted("e1", EvaluationType.FINAL, 4, now))

    assertEquals(EvaluationStatus.COMPLETED, evaluation.status)
    assertEquals(listOf(TestCaseResultStatus.PASSED, TestCaseResultStatus.WRONG_ANSWER), evaluation.testCaseResults.map { it.status })

    val faculty = GetSubmissionResultResponse.fromEvaluation(evaluation, isFaculty = true)
    val student = GetSubmissionResultResponse.fromEvaluation(evaluation, isFaculty = false)

    assertEquals(50.0, faculty.percentage)
    assertEquals(1, faculty.passedCount)
    assertEquals(2, faculty.testCases?.size)
    assertEquals(50.0, student.percentage)
    assertNull(student.testCases)
    assertNull(student.compilationMessage)
  }

  @Test
  fun `marks every case as a compilation error when the code does not compile`() {
    val evaluation = evaluation("t1", "t2")
    `when`(repository.findById("e1")).thenReturn(Optional.of(evaluation))

    service.applyEvent(EvaluationEvent.CompilationCompleted("e1", EvaluationType.FINAL, 1, now, false, "error: x"))
    service.applyEvent(EvaluationEvent.ExecutionCompleted("e1", EvaluationType.FINAL, 2, now))

    assertEquals("error: x", evaluation.compilationMessage)
    assertEquals(listOf(TestCaseResultStatus.COMPILATION_ERROR, TestCaseResultStatus.COMPILATION_ERROR), evaluation.testCaseResults.map { it.status })
    assertEquals(0.0, GetSubmissionResultResponse.fromEvaluation(evaluation, isFaculty = false).percentage)
  }

  @Test
  fun `skips a redelivered event`() {
    val evaluation = evaluation("t1")
    `when`(repository.findById("e1")).thenReturn(Optional.of(evaluation))

    service.applyEvent(EvaluationEvent.TestCaseCompleted("e1", EvaluationType.FINAL, 2, now, "t1", result(matched = true)))
    service.applyEvent(EvaluationEvent.TestCaseCompleted("e1", EvaluationType.FINAL, 2, now, "t1", result(matched = false)))

    assertEquals(TestCaseResultStatus.PASSED, evaluation.testCaseResults.single().status)
  }
}