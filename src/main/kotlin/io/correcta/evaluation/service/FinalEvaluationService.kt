package io.correcta.evaluation.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentQuestionView
import io.correcta.core.outbox.Outbox
import io.correcta.core.utils.SourceCodeExt.trimBlankLines
import io.correcta.evaluation.api.messaging.EvaluationMessaging
import io.correcta.evaluation.api.messaging.EvaluationPart
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.entities.CriterionEvidence
import io.correcta.evaluation.entities.CriterionResult
import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.entities.SourcePosition
import io.correcta.evaluation.entities.TestCaseResult
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.messaging.evaluation.models.DispatchLLMGatewayRequest
import io.correcta.evaluation.messaging.evaluation.models.DispatchWorkerRequest
import io.correcta.evaluation.messaging.events.models.CriterionEvaluationResult
import io.correcta.evaluation.messaging.events.models.EvaluationEvent
import io.correcta.evaluation.models.enums.TestcaseType
import io.correcta.evaluation.repositories.EvaluationRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * FINAL evaluation of a submission: runs every test case of the question (public, private and evaluation ones) and has
 * the LLM rate its criteria, keeping the outcome of both in the database. Faculty may run either part again. No grade is computed.
 */
@Service
class FinalEvaluationService(
  val assessmentApi: AssessmentApi,
  val evaluationRepository: EvaluationRepository,
  val outbox: Outbox,
  val requestValidator: TriggerEvaluationRequestValidator,
) {

  /**
   * The first trigger of a submission creates its evaluation, with one pending result per test case and per criterion, and
   * dispatches both parts. A trigger with [TriggerEvaluationRequest.reevaluatedParts] runs those parts of the existing
   * evaluation again, against the question as it is now. Any other repeated trigger is ignored.
   */
  @Transactional
  fun execute(request: TriggerEvaluationRequest) {
    requestValidator.validate(request)

    val submissionId = requireNotNull(request.submissionId) { "Invalid request: a FINAL evaluation needs the submission id." }
    val existing = evaluationRepository.findBySubmissionId(submissionId)
    val reevaluatedParts = request.reevaluatedParts

    if (existing != null && reevaluatedParts.isNullOrEmpty()) {
      log.info("Submission {} already has an evaluation; ignoring the repeated trigger.", submissionId)

      return
    }

    val question = assessmentApi.getQuestion(
      assessmentId = request.assessmentId,
      questionId = request.questionId,
      language = request.language.uppercase(),
    )
    val parts = if (existing == null) EvaluationPart.entries.toSet() else reevaluatedParts!!
    val evaluation = existing ?: Evaluation(
      submissionId = submissionId,
      workspaceId = request.workspaceId,
      assessmentId = request.assessmentId,
      questionId = request.questionId,
      studentProfileId = request.studentProfileId,
      revision = request.revision,
      status = EvaluationStatus.QUEUED,
      testCaseEvaluationStatus = EvaluationStatus.QUEUED,
      criteriaEvaluationStatus = EvaluationStatus.QUEUED,
    )

    // Old results leave before new ones come in: their unique indexes would clash in one flush.
    if (EvaluationPart.TEST_CASES in parts) evaluation.testCaseResults.clear()
    if (EvaluationPart.CRITERIA in parts) evaluation.criterionResults.clear()
    if (existing != null) evaluationRepository.saveAndFlush(evaluation)

    if (EvaluationPart.TEST_CASES in parts) evaluation.prepareTestCases(question)
    if (EvaluationPart.CRITERIA in parts) evaluation.prepareCriteria(question)

    evaluation.refreshStatus()

    // Nothing to run in either part: refreshStatus never says so, the evaluation does.
    if (evaluation.testCaseEvaluationStatus == EvaluationStatus.SKIPPED && evaluation.criteriaEvaluationStatus == EvaluationStatus.SKIPPED) {
      evaluation.status = EvaluationStatus.SKIPPED
    }

    val saved = evaluationRepository.saveAndFlush(evaluation)
    val dispatchesTestCases = EvaluationPart.TEST_CASES in parts && saved.testCaseEvaluationStatus != EvaluationStatus.SKIPPED
    val dispatchesCriteria = EvaluationPart.CRITERIA in parts && saved.criteriaEvaluationStatus != EvaluationStatus.SKIPPED

    if (dispatchesTestCases) {
      outbox.enqueue(
        EvaluationMessaging.EXCHANGE,
        EvaluationMessaging.DISPATCH_RUNNER_KEY,
        DispatchWorkerRequest(
          dispatcherId = saved.testCaseDispatchId,
          dispatchingType = request.type,
          harness = question.harness,
          sourceCode = request.sourceCode,
          language = request.language,
          testCases = question.testcases,
        ),
      )
    }

    if (dispatchesCriteria) {
      outbox.enqueue(
        EvaluationMessaging.EXCHANGE,
        EvaluationMessaging.DISPATCH_LLM_GATEWAY_KEY,
        DispatchLLMGatewayRequest(
          dispatcherId = saved.criteriaDispatchId,
          statement = question.statement,
          harness = question.harness,
          sourceCode = request.sourceCode.trimBlankLines(),
          language = request.language,
          criteria = question.criteria,
        ),
      )
    }

    log.info(
      "Final evaluation {} of submission {} {}: {} test cases {}, {} criteria {}.",
      saved.id,
      submissionId,
      if (existing == null) "created" else "re-evaluated ($parts)",
      question.testcases.size,
      if (dispatchesTestCases) "dispatched" else "kept",
      question.criteria.size,
      if (dispatchesCriteria) "dispatched" else "kept",
    )
  }

  /** A fresh test case run under a new dispatcher id: one pending result per test case, or SKIPPED without any. */
  private fun Evaluation.prepareTestCases(question: AssessmentQuestionView) {
    testCaseDispatchId = UUID.randomUUID().toString()
    testCaseEvaluationStatus = if (question.testcases.isEmpty()) EvaluationStatus.SKIPPED else EvaluationStatus.QUEUED
    compilationSucceeded = null
    compilationMessage = null
    errorMessage = null
    lastSequenceNumber = null

    // Hibernate's association management (build.gradle.kts) adds each result to testCaseResults.
    question.testcases.sortedBy { it.position }.forEach { testcase ->
      TestCaseResult(
        evaluation = this,
        testCaseId = testcase.id,
        position = testcase.position,
        type = TestcaseType.valueOf(testcase.type),
      )
    }
  }

  /** A fresh criteria rating under a new dispatcher id: one unrated result per criterion, or SKIPPED without any. */
  private fun Evaluation.prepareCriteria(question: AssessmentQuestionView) {
    criteriaDispatchId = UUID.randomUUID().toString()
    criteriaEvaluationStatus = if (question.criteria.isEmpty()) EvaluationStatus.SKIPPED else EvaluationStatus.QUEUED
    criteriaErrorMessage = null
    criteriaLastSequenceNumber = null

    // Hibernate's association management (build.gradle.kts) adds each result to criterionResults.
    question.criteria.forEach { criterion ->
      CriterionResult(
        evaluation = this,
        criterionId = criterion.id,
        title = criterion.title,
        description = criterion.description,
        weight = criterion.weight,
      )
    }
  }

  /**
   * Applies one event: a worker event to the test case part, an LLM gateway event to the criteria part.
   * Each part skips its redelivered events and the events that arrive after it ended.
   */
  @Transactional
  fun applyEvent(event: EvaluationEvent) {
    val evaluation = when (event) {
      is EvaluationEvent.CriteriaEvaluationEvent -> evaluationRepository.findByCriteriaDispatchId(event.dispatcherId)
      else -> evaluationRepository.findByTestCaseDispatchId(event.dispatcherId)
    }

    if (evaluation == null) {
      log.warn("No final evaluation dispatched as {}, or a later run replaced it; skipping event #{}.", event.dispatcherId, event.sequenceNumber)

      return
    }

    when (event) {
      is EvaluationEvent.CriteriaEvaluationEvent -> applyCriteriaEvent(evaluation, event)
      else -> applyTestCaseEvent(evaluation, event)
    }

    evaluation.refreshStatus()

    if (evaluation.status.isTerminal()) log.info("Final evaluation {} ended: {}.", evaluation.id, evaluation.status)
  }

  private fun applyTestCaseEvent(evaluation: Evaluation, event: EvaluationEvent) {
    val lastSequenceNumber = evaluation.lastSequenceNumber

    if (lastSequenceNumber != null && event.sequenceNumber <= lastSequenceNumber) {
      log.debug("Skipping event #{} of {}: already applied up to #{}.", event.sequenceNumber, evaluation.id, lastSequenceNumber)

      return
    }

    if (evaluation.testCaseEvaluationStatus.isTerminal()) {
      log.warn("Skipping event #{} of {}: test cases already {}.", event.sequenceNumber, evaluation.id, evaluation.testCaseEvaluationStatus)

      return
    }

    when (event) {
      is EvaluationEvent.ExecutionStarted,
      is EvaluationEvent.CompilationStarted,
      -> evaluation.testCaseEvaluationStatus = EvaluationStatus.RUNNING

      is EvaluationEvent.CompilationCompleted -> {
        evaluation.testCaseEvaluationStatus = EvaluationStatus.RUNNING
        evaluation.compilationSucceeded = event.success
        evaluation.compilationMessage = event.compilerOutput
      }

      is EvaluationEvent.TestCaseStarted -> evaluation.resultOf(event.testcaseId)?.apply {
        status = TestCaseResultStatus.RUNNING
        startedAt = event.occurredAt
      }

      is EvaluationEvent.TestCaseCompleted -> evaluation.resultOf(event.testcaseId)?.apply {
        status = event.result.toStatus()
        executionTimeMs = event.result.executionTimeMs
        memoryUsageBytes = event.result.memoryUsageBytes
        actualOutput = event.result.stdout
        errorMessage = event.result.errorMessage()
        completedAt = event.occurredAt
      }

      is EvaluationEvent.ExecutionCompleted -> {
        evaluation.testCaseEvaluationStatus = EvaluationStatus.COMPLETED
        evaluation.closeUnfinishedResults(
          if (evaluation.compilationSucceeded == false) TestCaseResultStatus.COMPILATION_ERROR else TestCaseResultStatus.SKIPPED,
        )
      }

      is EvaluationEvent.ExecutionFailed -> {
        evaluation.testCaseEvaluationStatus = EvaluationStatus.FAILED
        evaluation.errorMessage = event.errorMessage
        evaluation.closeUnfinishedResults(TestCaseResultStatus.SKIPPED)
      }

      is EvaluationEvent.ExecutionCancelled -> {
        evaluation.testCaseEvaluationStatus = EvaluationStatus.CANCELLED
        evaluation.closeUnfinishedResults(TestCaseResultStatus.SKIPPED)
      }

      is EvaluationEvent.CriteriaEvaluationEvent -> error("Criteria events are applied by applyCriteriaEvent.")
    }

    evaluation.lastSequenceNumber = event.sequenceNumber
  }

  private fun applyCriteriaEvent(evaluation: Evaluation, event: EvaluationEvent.CriteriaEvaluationEvent) {
    val lastSequenceNumber = evaluation.criteriaLastSequenceNumber

    if (lastSequenceNumber != null && event.sequenceNumber <= lastSequenceNumber) {
      log.debug("Skipping criteria event #{} of {}: already applied up to #{}.", event.sequenceNumber, evaluation.id, lastSequenceNumber)

      return
    }

    if (evaluation.criteriaEvaluationStatus.isTerminal()) {
      log.warn("Skipping criteria event #{} of {}: criteria already {}.", event.sequenceNumber, evaluation.id, evaluation.criteriaEvaluationStatus)

      return
    }

    when (event) {
      is EvaluationEvent.CriteriaEvaluationStarted -> evaluation.criteriaEvaluationStatus = EvaluationStatus.RUNNING

      is EvaluationEvent.CriteriaEvaluationCompleted -> {
        event.results.forEach { result -> evaluation.criterionResultOf(result.criterionId)?.rate(result, event) }

        val unrated = evaluation.criterionResults.filter { it.rating == null }.map { it.criterionId }
        if (unrated.isNotEmpty()) log.warn("Final evaluation {} completed with unrated criteria {}.", evaluation.id, unrated)

        evaluation.criteriaEvaluationStatus = EvaluationStatus.COMPLETED
      }

      is EvaluationEvent.CriteriaEvaluationFailed -> {
        evaluation.criteriaEvaluationStatus = EvaluationStatus.FAILED
        evaluation.criteriaErrorMessage = event.errorMessage
      }
    }

    evaluation.criteriaLastSequenceNumber = event.sequenceNumber
  }

  /** Copies the gateway rating into the result. A position core-service cannot parse is dropped, not the whole event. */
  private fun CriterionResult.rate(result: CriterionEvaluationResult, event: EvaluationEvent) {
    rating = result.rating
    completedAt = event.occurredAt
    evidences.clear()

    // Hibernate's association management (build.gradle.kts) adds each evidence to evidences.
    result.evidences.forEachIndexed { index, evidence ->
      CriterionEvidence(
        criterionResult = this,
        ordinal = index,
        type = evidence.type,
        impact = evidence.impact,
        comment = evidence.comment,
        positions = evidence.positions.mapNotNull { text ->
          runCatching { SourcePosition.parse(text) }
            .onFailure { log.warn("Dropping source position '{}' of criterion {} in {}: {}", text, criterionId, event.dispatcherId, it.message) }
            .getOrNull()
        }.toMutableList(),
      )
    }
  }

  private fun Evaluation.resultOf(testCaseId: String): TestCaseResult? = testCaseResults.firstOrNull { it.testCaseId == testCaseId }
    ?: null.also { log.warn("Final evaluation {} has no test case {}; ignoring its event.", id, testCaseId) }

  private fun Evaluation.criterionResultOf(criterionId: String): CriterionResult? = criterionResults.firstOrNull { it.criterionId == criterionId }
    ?: null.also { log.warn("Final evaluation {} has no criterion {}; ignoring its rating.", id, criterionId) }

  private fun Evaluation.closeUnfinishedResults(status: TestCaseResultStatus) {
    testCaseResults
      .filter { it.status == TestCaseResultStatus.PENDING || it.status == TestCaseResultStatus.RUNNING }
      .forEach { it.status = status }
  }

  companion object {
    private val log = LoggerFactory.getLogger(FinalEvaluationService::class.java)
  }
}

/**
 * Combines the test case and criteria statuses into [Evaluation.status]. A SKIPPED part is left out, so the overall status is never SKIPPED.
 * Terminal only when every part is terminal:
 * then FAILED if a part failed, else CANCELLED if a part was cancelled, else COMPLETED. Before that, QUEUED while every part is queued, else RUNNING.
 */
internal fun Evaluation.refreshStatus() {
  val parts = listOf(testCaseEvaluationStatus, criteriaEvaluationStatus).filter { it != EvaluationStatus.SKIPPED }

  status = when {
    parts.any { !it.isTerminal() } -> if (parts.all { it == EvaluationStatus.QUEUED }) EvaluationStatus.QUEUED else EvaluationStatus.RUNNING
    EvaluationStatus.FAILED in parts -> EvaluationStatus.FAILED
    EvaluationStatus.CANCELLED in parts -> EvaluationStatus.CANCELLED
    else -> EvaluationStatus.COMPLETED
  }
}

internal fun EvaluationStatus.isTerminal(): Boolean = this == EvaluationStatus.COMPLETED ||
  this == EvaluationStatus.FAILED ||
  this == EvaluationStatus.CANCELLED ||
  this == EvaluationStatus.SKIPPED