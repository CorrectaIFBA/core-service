package io.correcta.evaluation.service

import com.fasterxml.jackson.databind.ObjectMapper
import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentCriterionView
import io.correcta.assessment.api.AssessmentQuestionView
import io.correcta.assessment.api.AssessmentTestcaseView
import io.correcta.core.outbox.Outbox
import io.correcta.core.outbox.OutboxMessageRepository
import io.correcta.evaluation.api.messaging.EvaluationMessaging
import io.correcta.evaluation.api.messaging.EvaluationPart
import io.correcta.evaluation.api.messaging.EvaluationType
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.config.PreviewExecutionProperties
import io.correcta.evaluation.entities.CriterionEvidence
import io.correcta.evaluation.entities.CriterionEvidenceType
import io.correcta.evaluation.entities.CriterionResult
import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.entities.SourcePosition
import io.correcta.evaluation.entities.TestCaseResult
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.messaging.evaluation.models.DispatchWorkerRequest
import io.correcta.evaluation.messaging.events.models.CriterionEvaluationEvidence
import io.correcta.evaluation.messaging.events.models.CriterionEvaluationResult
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
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.Clock
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    testCaseDispatchId = "e1",
    criteriaDispatchId = "e1",
    submissionId = "sub1",
    workspaceId = "w1",
    assessmentId = "a1",
    questionId = "q1",
    studentProfileId = "s1",
    revision = 4,
    status = EvaluationStatus.QUEUED,
    testCaseEvaluationStatus = EvaluationStatus.QUEUED,
    criteriaEvaluationStatus = EvaluationStatus.SKIPPED,
    createdAt = now,
    updatedAt = now,
  ).also { evaluation ->
    testCaseIds.forEachIndexed { index, id ->
      TestCaseResult(evaluation = evaluation, testCaseId = id, position = index, type = TestcaseType.PUBLIC)
    }
  }

  /** Both parts of [evaluation] answer to the dispatcher id "e1". */
  private fun stubDispatches(evaluation: Evaluation) {
    `when`(repository.findByTestCaseDispatchId("e1")).thenReturn(evaluation)
    `when`(repository.findByCriteriaDispatchId("e1")).thenReturn(evaluation)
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
    `when`(assessmentApi.getQuestion("a1", "q1", "C", null)).thenReturn(
      AssessmentQuestionView(
        id = "q1",
        assessmentId = "a1",
        statement = "",
        language = "C",
        harness = "",
        testcases = listOf(testcase("t2", 1, TestcaseType.EVALUATION), testcase("t1", 0, TestcaseType.PUBLIC)),
        criteria = emptyList(),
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
    assertEquals(EvaluationStatus.SKIPPED, captor.value.criteriaEvaluationStatus)
    verify(outbox).enqueue(anyString(), anyString(), any<Any>() ?: Unit)
  }

  @Test
  fun `copies every criterion into a pending result and dispatches it to the LLM gateway`() {
    `when`(assessmentApi.getQuestion("a1", "q1", "C", null)).thenReturn(
      AssessmentQuestionView(
        id = "q1",
        assessmentId = "a1",
        statement = "",
        language = "C",
        harness = "",
        testcases = listOf(testcase("t1", 0, TestcaseType.PUBLIC)),
        criteria = listOf(AssessmentCriterionView("c1", "q1", "Recursive factorial", "Uses recursion", 2.0, now.toString(), now.toString())),
      ),
    )
    `when`(repository.saveAndFlush(any(Evaluation::class.java))).thenAnswer { invocation ->
      (invocation.arguments[0] as Evaluation).also { it.id = "e1" }
    }

    service.execute(request)

    val captor = org.mockito.ArgumentCaptor.forClass(Evaluation::class.java)
    verify(repository).saveAndFlush(captor.capture())
    assertEquals(EvaluationStatus.QUEUED, captor.value.criteriaEvaluationStatus)
    val criterion = captor.value.criterionResults.single()
    assertEquals("c1", criterion.criterionId)
    assertEquals("Recursive factorial", criterion.title)
    assertEquals("Uses recursion", criterion.description)
    assertEquals(2.0, criterion.weight)
    assertNull(criterion.rating)
    verify(outbox, times(2)).enqueue(anyString(), anyString(), any<Any>() ?: Unit)
  }

  @Test
  fun `stays running while the criteria are not rated after the test cases end`() {
    val evaluation = evaluation("t1").apply { criteriaEvaluationStatus = EvaluationStatus.QUEUED }
    stubDispatches(evaluation)

    service.applyEvent(EvaluationEvent.ExecutionCompleted("e1", EvaluationType.FINAL, 1, now))

    assertEquals(EvaluationStatus.COMPLETED, evaluation.testCaseEvaluationStatus)
    assertEquals(EvaluationStatus.RUNNING, evaluation.status)

    evaluation.criteriaEvaluationStatus = EvaluationStatus.COMPLETED
    evaluation.refreshStatus()
    assertEquals(EvaluationStatus.COMPLETED, evaluation.status)

    evaluation.criteriaEvaluationStatus = EvaluationStatus.FAILED
    evaluation.refreshStatus()
    assertEquals(EvaluationStatus.FAILED, evaluation.status)
  }

  @Test
  fun `re-evaluates only the criteria, under a new dispatcher id, and keeps the test case results`() {
    val evaluation = evaluation("t1").apply {
      testCaseEvaluationStatus = EvaluationStatus.COMPLETED
      criteriaEvaluationStatus = EvaluationStatus.COMPLETED
      testCaseResults.single().status = TestCaseResultStatus.PASSED
      CriterionResult(evaluation = this, criterionId = "c1", title = "t", description = "d", weight = 1.0).rating = java.math.BigDecimal("0.5")
    }
    `when`(repository.findBySubmissionId("sub1")).thenReturn(evaluation)
    `when`(assessmentApi.getQuestion("a1", "q1", "C", null)).thenReturn(
      AssessmentQuestionView(
        id = "q1",
        assessmentId = "a1",
        statement = "",
        language = "C",
        harness = "",
        testcases = listOf(testcase("t1", 0, TestcaseType.PUBLIC)),
        criteria = listOf(AssessmentCriterionView("c1", "q1", "Recursive factorial", "Uses recursion", 2.0, now.toString(), now.toString())),
      ),
    )
    `when`(repository.saveAndFlush(any(Evaluation::class.java))).thenAnswer { it.arguments[0] }

    service.execute(request.copy(reevaluatedParts = setOf(EvaluationPart.CRITERIA)))

    assertEquals(TestCaseResultStatus.PASSED, evaluation.testCaseResults.single().status)
    assertEquals("e1", evaluation.testCaseDispatchId)
    assertTrue(evaluation.criteriaDispatchId != "e1")
    assertEquals(EvaluationStatus.QUEUED, evaluation.criteriaEvaluationStatus)
    assertNull(evaluation.criterionResults.single().rating)
    assertEquals(EvaluationStatus.RUNNING, evaluation.status)
    verify(outbox).enqueue((Mockito.eq(EvaluationMessaging.EXCHANGE) ?: ""), (Mockito.eq(EvaluationMessaging.DISPATCH_LLM_GATEWAY_KEY) ?: ""), any<Any>() ?: Unit)
    verify(outbox, never()).enqueue(anyString(), (Mockito.eq(EvaluationMessaging.DISPATCH_RUNNER_KEY) ?: ""), any<Any>() ?: Unit)
  }

  private fun stubQuestion(vararg testCaseIds: String) {
    `when`(assessmentApi.getQuestion("a1", "q1", "C", null)).thenReturn(
      AssessmentQuestionView(
        id = "q1",
        assessmentId = "a1",
        statement = "",
        language = "C",
        harness = "",
        testcases = testCaseIds.mapIndexed { index, id -> testcase(id, index, TestcaseType.PUBLIC) },
        criteria = emptyList(),
      ),
    )
    `when`(repository.saveAndFlush(any(Evaluation::class.java))).thenAnswer { it.arguments[0] }
  }

  private fun rerunTestCases(vararg ids: String) = service.execute(
    request.copy(reevaluatedParts = setOf(EvaluationPart.TEST_CASES), reevaluatedTestCaseIds = ids.toSet()),
  )

  private fun dispatchedTestCaseIds(): List<String> {
    val payload = Mockito.mockingDetails(outbox).invocations
      .last { it.method.name == "enqueue" && it.arguments[1] == EvaluationMessaging.DISPATCH_RUNNER_KEY }
      .arguments[2] as DispatchWorkerRequest

    return payload.testCases.map { it.id }
  }

  private fun Evaluation.statusesById() = testCaseResults.associate { it.testCaseId to it.status }

  @Test
  fun `runs only the edited test case again and keeps the other results`() {
    val evaluation = evaluation("t1", "t2").apply {
      testCaseEvaluationStatus = EvaluationStatus.COMPLETED
      testCaseResults.forEach { it.status = TestCaseResultStatus.PASSED }
    }
    `when`(repository.findBySubmissionId("sub1")).thenReturn(evaluation)
    stubQuestion("t1", "t2", "t3")

    rerunTestCases("t2", "t3")

    assertEquals(mapOf("t1" to TestCaseResultStatus.PASSED, "t2" to TestCaseResultStatus.PENDING), evaluation.statusesById())
    assertEquals(listOf("t2"), dispatchedTestCaseIds())
    assertEquals(EvaluationStatus.QUEUED, evaluation.testCaseEvaluationStatus)
    assertTrue(evaluation.testCaseDispatchId != "e1")
  }

  @Test
  fun `an edit during a run also runs the test cases that run had not finished`() {
    val evaluation = evaluation("t1", "t2", "t3").apply {
      testCaseEvaluationStatus = EvaluationStatus.RUNNING
      testCaseResults[0].status = TestCaseResultStatus.PASSED
      testCaseResults[1].status = TestCaseResultStatus.PASSED
    }
    `when`(repository.findBySubmissionId("sub1")).thenReturn(evaluation)
    stubQuestion("t1", "t2", "t3")

    rerunTestCases("t1")

    assertEquals(listOf("t1", "t3"), dispatchedTestCaseIds())
    assertEquals(TestCaseResultStatus.PASSED, evaluation.statusesById()["t2"])
  }

  @Test
  fun `an edit after a failed run runs every test case`() {
    val evaluation = evaluation("t1", "t2").apply {
      testCaseEvaluationStatus = EvaluationStatus.FAILED
      testCaseResults.forEach { it.status = TestCaseResultStatus.SKIPPED }
    }
    `when`(repository.findBySubmissionId("sub1")).thenReturn(evaluation)
    stubQuestion("t1", "t2")

    rerunTestCases("t1")

    assertEquals(listOf("t1", "t2"), dispatchedTestCaseIds())
  }

  @Test
  fun `an edited test case the evaluation never ran changes nothing`() {
    val evaluation = evaluation("t1").apply {
      testCaseEvaluationStatus = EvaluationStatus.COMPLETED
      testCaseResults.single().status = TestCaseResultStatus.PASSED
    }
    `when`(repository.findBySubmissionId("sub1")).thenReturn(evaluation)
    stubQuestion("t1", "t2")

    rerunTestCases("t2")

    assertEquals("e1", evaluation.testCaseDispatchId)
    verify(outbox, never()).enqueue(anyString(), anyString(), any<Any>() ?: Unit)
  }

  @Test
  fun `removes the results of deleted test cases and criteria`() {
    val evaluation = evaluation("t1", "t2").apply {
      status = EvaluationStatus.COMPLETED
      testCaseEvaluationStatus = EvaluationStatus.COMPLETED
      criteriaEvaluationStatus = EvaluationStatus.COMPLETED
      testCaseResults[0].status = TestCaseResultStatus.PASSED
      testCaseResults[1].status = TestCaseResultStatus.WRONG_ANSWER
      CriterionResult(evaluation = this, criterionId = "c1", title = "t", description = "d", weight = 1.0)
    }
    `when`(repository.findByAssessmentIdAndQuestionId("a1", "q1")).thenReturn(listOf(evaluation))

    service.removeResults("a1", "q1", setOf("t2"), emptySet())

    assertEquals(listOf("t1"), evaluation.testCaseResults.map { it.testCaseId })
    assertEquals(100.0, GetSubmissionResultResponse.percentageOf(evaluation))
    assertEquals(1, evaluation.criterionResults.size)

    service.removeResults("a1", "q1", emptySet(), setOf("c1"))

    assertTrue(evaluation.criterionResults.isEmpty())
    assertEquals(EvaluationStatus.SKIPPED, evaluation.criteriaEvaluationStatus)
    assertEquals(EvaluationStatus.COMPLETED, evaluation.status)

    service.removeResults("a1", "q1", setOf("t1"), emptySet())

    assertEquals(EvaluationStatus.SKIPPED, evaluation.status)
  }

  @Test
  fun `ignores events of a run that a re-evaluation replaced`() {
    val evaluation = evaluation("t1").apply { testCaseDispatchId = "e2" }
    `when`(repository.findByTestCaseDispatchId("e2")).thenReturn(evaluation)

    service.applyEvent(EvaluationEvent.ExecutionCompleted("e1", EvaluationType.FINAL, 1, now))

    assertEquals(EvaluationStatus.QUEUED, evaluation.testCaseEvaluationStatus)
  }

  @Test
  fun `ignores a repeated trigger for the same submission`() {
    `when`(repository.findBySubmissionId("sub1")).thenReturn(evaluation("t1"))

    service.execute(request)

    verify(repository, never()).saveAndFlush(any(Evaluation::class.java))
    verify(outbox, never()).enqueue(anyString(), anyString(), any<Any>() ?: Unit)
  }

  @Test
  fun `saves the test case results and completes with the share of passed cases`() {
    val evaluation = evaluation("t1", "t2")
    stubDispatches(evaluation)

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
  fun `faculty get the criteria status and results, with their evidences, and students get neither`() {
    val evaluation = evaluation("t1").apply { criteriaEvaluationStatus = EvaluationStatus.COMPLETED }
    CriterionResult(
      evaluation = evaluation,
      criterionId = "c1",
      title = "Recursive factorial",
      description = "Uses recursion",
      weight = 2.0,
      rating = java.math.BigDecimal("0.75"),
      completedAt = now,
    ).also { result ->
      result.evidences += CriterionEvidence(
        criterionResult = result,
        ordinal = 0,
        type = CriterionEvidenceType.WARNING,
        impact = java.math.BigDecimal("-0.15"),
        comment = "Pivot is always the last element.",
        positions = mutableListOf(SourcePosition.parse("215-231")),
      )
    }

    val faculty = GetSubmissionResultResponse.fromEvaluation(evaluation, isFaculty = true)
    val student = GetSubmissionResultResponse.fromEvaluation(evaluation, isFaculty = false)

    assertEquals(EvaluationStatus.COMPLETED, faculty.criteriaEvaluationStatus)
    assertEquals("c1", faculty.criteria!!.single().criterionId)
    assertNull(student.criteriaEvaluationStatus)
    assertNull(student.criteria)

    val json = ObjectMapper().findAndRegisterModules().readTree(ObjectMapper().findAndRegisterModules().writeValueAsString(faculty))
    val criterion = json["criteria"][0]
    assertEquals(0.75, criterion["rating"].asDouble())
    assertEquals("Recursive factorial", criterion["title"].asText())
    assertEquals("Uses recursion", criterion["description"].asText())
    assertEquals("WARNING", criterion["evidences"][0]["type"].asText())
    assertEquals(-0.15, criterion["evidences"][0]["impact"].asDouble())
    val position = criterion["evidences"][0]["positions"][0]
    assertEquals(215, position["startLine"].asInt())
    assertTrue(position["startColumn"].isNull)
    assertEquals(231, position["endLine"].asInt())
  }

  @Test
  fun `marks every case as a compilation error when the code does not compile`() {
    val evaluation = evaluation("t1", "t2")
    stubDispatches(evaluation)

    service.applyEvent(EvaluationEvent.CompilationCompleted("e1", EvaluationType.FINAL, 1, now, false, "error: x"))
    service.applyEvent(EvaluationEvent.ExecutionCompleted("e1", EvaluationType.FINAL, 2, now))

    assertEquals("error: x", evaluation.compilationMessage)
    assertEquals(listOf(TestCaseResultStatus.COMPILATION_ERROR, TestCaseResultStatus.COMPILATION_ERROR), evaluation.testCaseResults.map { it.status })
    assertEquals(0.0, GetSubmissionResultResponse.fromEvaluation(evaluation, isFaculty = false).percentage)
  }

  @Test
  fun `skips a redelivered event`() {
    val evaluation = evaluation("t1")
    stubDispatches(evaluation)

    service.applyEvent(EvaluationEvent.TestCaseCompleted("e1", EvaluationType.FINAL, 2, now, "t1", result(matched = true)))
    service.applyEvent(EvaluationEvent.TestCaseCompleted("e1", EvaluationType.FINAL, 2, now, "t1", result(matched = false)))

    assertEquals(TestCaseResultStatus.PASSED, evaluation.testCaseResults.single().status)
  }

  private fun evaluationWithCriterion() = evaluation("t1").apply { criteriaEvaluationStatus = EvaluationStatus.QUEUED }.also { evaluation ->
    CriterionResult(evaluation = evaluation, criterionId = "c1", title = "Recursive factorial", description = "Uses recursion", weight = 2.0)
  }

  private fun rating(rating: String, vararg positions: String) = CriterionEvaluationResult(
    criterionId = "c1",
    rating = java.math.BigDecimal(rating),
    evidences = listOf(
      CriterionEvaluationEvidence(CriterionEvidenceType.WARNING, java.math.BigDecimal("-0.15"), "Fixed pivot.", positions.toList()),
    ),
  )

  @Test
  fun `saves the criteria ratings from the gateway, apart from the worker sequence`() {
    val evaluation = evaluationWithCriterion()
    stubDispatches(evaluation)

    service.applyEvent(EvaluationEvent.ExecutionStarted("e1", EvaluationType.FINAL, 1, now))
    service.applyEvent(EvaluationEvent.CompilationStarted("e1", EvaluationType.FINAL, 2, now))
    service.applyEvent(EvaluationEvent.CriteriaEvaluationStarted("e1", EvaluationType.FINAL, 1, now))
    assertEquals(EvaluationStatus.RUNNING, evaluation.criteriaEvaluationStatus)

    service.applyEvent(EvaluationEvent.CriteriaEvaluationCompleted("e1", EvaluationType.FINAL, 2, now, listOf(rating("0.85", "215-231", "line 3"))))

    assertEquals(EvaluationStatus.COMPLETED, evaluation.criteriaEvaluationStatus)
    assertEquals(2L, evaluation.lastSequenceNumber)
    assertEquals(2L, evaluation.criteriaLastSequenceNumber)
    val criterion = evaluation.criterionResults.single()
    assertEquals(java.math.BigDecimal("0.85"), criterion.rating)
    assertEquals(now, criterion.completedAt)
    assertEquals(listOf("215-231"), criterion.evidences.single().positions.map { it.toString() })
    assertEquals(EvaluationStatus.RUNNING, evaluation.status)

    service.applyEvent(EvaluationEvent.ExecutionCompleted("e1", EvaluationType.FINAL, 3, now))
    assertEquals(EvaluationStatus.COMPLETED, evaluation.status)
  }

  @Test
  fun `keeps the first criteria outcome when the gateway sends it again`() {
    val evaluation = evaluationWithCriterion()
    stubDispatches(evaluation)

    service.applyEvent(EvaluationEvent.CriteriaEvaluationCompleted("e1", EvaluationType.FINAL, 2, now, listOf(rating("0.85"))))
    service.applyEvent(EvaluationEvent.CriteriaEvaluationStarted("e1", EvaluationType.FINAL, 1, now))
    service.applyEvent(EvaluationEvent.CriteriaEvaluationFailed("e1", EvaluationType.FINAL, 2, now, "late failure"))

    assertEquals(EvaluationStatus.COMPLETED, evaluation.criteriaEvaluationStatus)
    assertNull(evaluation.criteriaErrorMessage)
  }

  @Test
  fun `fails the evaluation when the gateway cannot rate the criteria`() {
    val evaluation = evaluationWithCriterion()
    stubDispatches(evaluation)

    service.applyEvent(EvaluationEvent.ExecutionCompleted("e1", EvaluationType.FINAL, 1, now))
    service.applyEvent(EvaluationEvent.CriteriaEvaluationFailed("e1", EvaluationType.FINAL, 2, now, "LLM did not rate criteria: [c1]"))

    assertEquals(EvaluationStatus.FAILED, evaluation.criteriaEvaluationStatus)
    assertEquals("LLM did not rate criteria: [c1]", evaluation.criteriaErrorMessage)
    assertNull(evaluation.errorMessage)
    assertEquals(EvaluationStatus.FAILED, evaluation.status)

    assertEquals("LLM did not rate criteria: [c1]", GetSubmissionResultResponse.fromEvaluation(evaluation, isFaculty = true).criteriaErrorMessage)
    assertNull(GetSubmissionResultResponse.fromEvaluation(evaluation, isFaculty = false).criteriaErrorMessage)
  }
}