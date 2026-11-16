package io.correcta.evaluation.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.core.outbox.Outbox
import io.correcta.evaluation.api.messaging.EvaluationMessaging
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.entities.TestCaseResult
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.messaging.evaluation.models.DispatchWorkerRequest
import io.correcta.evaluation.messaging.events.models.EvaluationEvent
import io.correcta.evaluation.models.enums.TestcaseType
import io.correcta.evaluation.repositories.EvaluationRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * FINAL evaluation of a submission: runs every test case of the question (public, private and evaluation ones)
 * and keeps the compilation outcome and each test case result in the database. No grade is computed.
 */
@Service
class FinalEvaluationService(
  val assessmentApi: AssessmentApi,
  val evaluationRepository: EvaluationRepository,
  val outbox: Outbox,
  val requestValidator: TriggerEvaluationRequestValidator,
) {

  /** Creates the evaluation with one pending result per test case and dispatches it to the worker. Idempotent per submission. */
  @Transactional
  fun execute(request: TriggerEvaluationRequest) {
    requestValidator.validate(request)

    val submissionId = requireNotNull(request.submissionId) { "Invalid request: a FINAL evaluation needs the submission id." }

    if (evaluationRepository.existsBySubmissionId(submissionId)) {
      log.info("Submission {} already has an evaluation; ignoring the repeated trigger.", submissionId)

      return
    }

    val question = assessmentApi.getQuestion(
      assessmentId = request.assessmentId,
      questionId = request.questionId,
      language = request.language.uppercase(),
    )

    val evaluation = Evaluation(
      submissionId = submissionId,
      workspaceId = request.workspaceId,
      assessmentId = request.assessmentId,
      questionId = request.questionId,
      studentProfileId = request.studentProfileId,
      revision = request.revision,
      status = EvaluationStatus.QUEUED,
    )

    // Hibernate's association management (build.gradle.kts) adds each result to evaluation.testCaseResults.
    question.testcases.sortedBy { it.position }.forEach { testcase ->
      TestCaseResult(
        evaluation = evaluation,
        testCaseId = testcase.id,
        position = testcase.position,
        type = TestcaseType.valueOf(testcase.type),
      )
    }

    val saved = evaluationRepository.saveAndFlush(evaluation)

    outbox.enqueue(
      EvaluationMessaging.EXCHANGE,
      EvaluationMessaging.DISPATCH_RUNNER_KEY,
      DispatchWorkerRequest(
        dispatcherId = saved.id!!,
        dispatchingType = request.type,
        harness = question.harness,
        sourceCode = request.sourceCode,
        language = request.language,
        testCases = question.testcases,
      ),
    )

    log.info("Final evaluation {} of submission {} dispatched with {} test cases.", saved.id, submissionId, question.testcases.size)
  }

  /** Applies one worker event. Redelivered events and events after the end are skipped. */
  @Transactional
  fun applyEvent(event: EvaluationEvent) {
    val evaluation = evaluationRepository.findById(event.dispatcherId).orElse(null)

    if (evaluation == null) {
      log.warn("Final evaluation {} not found; skipping event #{}.", event.dispatcherId, event.sequenceNumber)

      return
    }

    val lastSequenceNumber = evaluation.lastSequenceNumber

    if (lastSequenceNumber != null && event.sequenceNumber <= lastSequenceNumber) {
      log.debug("Skipping event #{} of {}: already applied up to #{}.", event.sequenceNumber, evaluation.id, lastSequenceNumber)

      return
    }

    if (evaluation.status.isTerminal()) {
      log.warn("Skipping event #{} of {}: evaluation already {}.", event.sequenceNumber, evaluation.id, evaluation.status)

      return
    }

    when (event) {
      is EvaluationEvent.ExecutionStarted,
      is EvaluationEvent.CompilationStarted,
      -> evaluation.status = EvaluationStatus.RUNNING

      is EvaluationEvent.CompilationCompleted -> {
        evaluation.status = EvaluationStatus.RUNNING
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
        evaluation.status = EvaluationStatus.COMPLETED
        evaluation.closeUnfinishedResults(
          if (evaluation.compilationSucceeded == false) TestCaseResultStatus.COMPILATION_ERROR else TestCaseResultStatus.SKIPPED,
        )
      }

      is EvaluationEvent.ExecutionFailed -> {
        evaluation.status = EvaluationStatus.FAILED
        evaluation.errorMessage = event.errorMessage
        evaluation.closeUnfinishedResults(TestCaseResultStatus.SKIPPED)
      }

      is EvaluationEvent.ExecutionCancelled -> {
        evaluation.status = EvaluationStatus.CANCELLED
        evaluation.closeUnfinishedResults(TestCaseResultStatus.SKIPPED)
      }
    }

    evaluation.lastSequenceNumber = event.sequenceNumber

    if (evaluation.status.isTerminal()) log.info("Final evaluation {} ended: {}.", evaluation.id, evaluation.status)
  }

  private fun Evaluation.resultOf(testCaseId: String): TestCaseResult? = testCaseResults.firstOrNull { it.testCaseId == testCaseId }
    ?: null.also { log.warn("Final evaluation {} has no test case {}; ignoring its event.", id, testCaseId) }

  private fun Evaluation.closeUnfinishedResults(status: TestCaseResultStatus) {
    testCaseResults
      .filter { it.status == TestCaseResultStatus.PENDING || it.status == TestCaseResultStatus.RUNNING }
      .forEach { it.status = status }
  }

  companion object {
    private val log = LoggerFactory.getLogger(FinalEvaluationService::class.java)
  }
}

internal fun EvaluationStatus.isTerminal(): Boolean = this == EvaluationStatus.COMPLETED ||
  this == EvaluationStatus.FAILED ||
  this == EvaluationStatus.CANCELLED