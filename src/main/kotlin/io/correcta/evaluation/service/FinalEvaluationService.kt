package io.correcta.evaluation.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentQuestionView
import io.correcta.assessment.api.AssessmentTestcaseView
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
   * evaluation again, against the question as it is now; [TriggerEvaluationRequest.reevaluatedTestCaseIds] limits the test
   * cases to those. Any other repeated trigger is ignored.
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

    val testcasesToRun = if (existing == null) question.testcases else existing.testCasesToRunAgain(question, request.reevaluatedTestCaseIds)
    val runsTestCases = EvaluationPart.TEST_CASES in parts && (testcasesToRun.isNotEmpty() || request.reevaluatedTestCaseIds == null)

    if (!runsTestCases && EvaluationPart.CRITERIA !in parts) {
      log.info("Submission {} has no result of the edited test cases; nothing to run again.", submissionId)

      return
    }

    // Old results leave before new ones come in: their unique indexes would clash in one flush.
    if (runsTestCases) {
      val keptIds = question.testcases.map { it.id }.toSet() - testcasesToRun.map { it.id }.toSet()

      evaluation.testCaseResults.removeAll { it.testCaseId !in keptIds }
    }
    if (EvaluationPart.CRITERIA in parts) evaluation.criterionResults.clear()
    if (existing != null) evaluationRepository.saveAndFlush(evaluation)

    if (runsTestCases) evaluation.prepareTestCases(testcasesToRun)
    if (EvaluationPart.CRITERIA in parts) evaluation.prepareCriteria(question)

    evaluation.refreshStatusOrSkip()

    val saved = evaluationRepository.saveAndFlush(evaluation)
    val dispatchesTestCases = runsTestCases && saved.testCaseEvaluationStatus != EvaluationStatus.SKIPPED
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
          testCases = testcasesToRun,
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
      testcasesToRun.size,
      if (dispatchesTestCases) "dispatched" else "kept",
      question.criteria.size,
      if (dispatchesCriteria) "dispatched" else "kept",
    )
  }

  /**
   * The test cases of the question to run again when only [editedIds] changed: the ones this evaluation has a result of,
   * plus the ones still waiting for the run that this one replaces. Every test case when [editedIds] is null, or when the
   * last run failed or was cancelled and so left no results worth keeping.
   */
  private fun Evaluation.testCasesToRunAgain(question: AssessmentQuestionView, editedIds: Set<String>?): List<AssessmentTestcaseView> {
    if (editedIds == null || testCaseEvaluationStatus == EvaluationStatus.FAILED || testCaseEvaluationStatus == EvaluationStatus.CANCELLED) {
      return question.testcases
    }

    val resultIds = testCaseResults
      .filter { it.testCaseId in editedIds || it.isUnfinished() }
      .map { it.testCaseId }
      .toSet()

    return question.testcases.filter { it.id in resultIds }
  }

  /**
   * Removes the results of deleted test cases and criteria from every evaluation of the question. The percentage follows,
   * because it is computed from the results left. A part left without results becomes SKIPPED.
   */
  @Transactional
  fun removeResults(assessmentId: String, questionId: String, testCaseIds: Set<String>, criterionIds: Set<String>) {
    for (evaluation in evaluationRepository.findByAssessmentIdAndQuestionId(assessmentId, questionId)) {
      val removedTestCases = evaluation.testCaseResults.removeAll { it.testCaseId in testCaseIds }
      val removedCriteria = evaluation.criterionResults.removeAll { it.criterionId in criterionIds }

      if (removedTestCases && evaluation.testCaseResults.isEmpty()) evaluation.testCaseEvaluationStatus = EvaluationStatus.SKIPPED
      if (removedCriteria && evaluation.criterionResults.isEmpty()) evaluation.criteriaEvaluationStatus = EvaluationStatus.SKIPPED
      if (removedTestCases || removedCriteria) evaluation.refreshStatusOrSkip()
    }

    log.info("Removed the results of test cases {} and criteria {} from question {}.", testCaseIds, criterionIds, questionId)
  }

  /** [refreshStatus], but SKIPPED when both parts are: refreshStatus never says so. */
  private fun Evaluation.refreshStatusOrSkip() {
    refreshStatus()

    if (testCaseEvaluationStatus == EvaluationStatus.SKIPPED && criteriaEvaluationStatus == EvaluationStatus.SKIPPED) {
      status = EvaluationStatus.SKIPPED
    }
  }

  /** A fresh run of [testcases] under a new dispatcher id: one pending result per test case, or SKIPPED without any. */
  private fun Evaluation.prepareTestCases(testcases: List<AssessmentTestcaseView>) {
    testCaseDispatchId = UUID.randomUUID().toString()
    testCaseEvaluationStatus = if (testcases.isEmpty()) EvaluationStatus.SKIPPED else EvaluationStatus.QUEUED
    compilationSucceeded = null
    compilationMessage = null
    errorMessage = null
    lastSequenceNumber = null

    // Hibernate's association management (build.gradle.kts) adds each result to testCaseResults.
    testcases.sortedBy { it.position }.forEach { testcase ->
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
      .filter { it.isUnfinished() }
      .forEach { it.status = status }
  }

  private fun TestCaseResult.isUnfinished(): Boolean = status == TestCaseResultStatus.PENDING || status == TestCaseResultStatus.RUNNING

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