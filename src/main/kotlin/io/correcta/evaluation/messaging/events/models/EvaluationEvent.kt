package io.correcta.evaluation.messaging.events.models

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import io.correcta.evaluation.api.messaging.EvaluationType
import io.correcta.evaluation.entities.CriterionEvidenceType
import java.math.BigDecimal
import java.time.Instant

/*
 * Events published to RabbitMQ for one dispatch. They mirror the runner's
 * ExecutionEvent stream (runner.proto), one subtype per payload.
 *
 * Wire format: JSON with a "type" field naming the subtype. evaluation-worker publishes
 * them and keeps the source copy (messaging/events/models); keep both identical.
 *
 * sequenceNumber comes from the runner and starts at 1. Events the worker makes
 * itself (a lost stream) continue the sequence of the last event received.
 *
 * The CRITERIA_EVALUATION_* events come from evaluation-criteria-llm-gateway, which keeps the source
 * copy of them (messaging/event/models). They have their own sequence, also from 1, applied apart
 * from the runner's (see Evaluation.criteriaLastSequenceNumber).
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes(
  JsonSubTypes.Type(value = EvaluationEvent.ExecutionStarted::class, name = "EXECUTION_STARTED"),
  JsonSubTypes.Type(value = EvaluationEvent.CompilationStarted::class, name = "COMPILATION_STARTED"),
  JsonSubTypes.Type(value = EvaluationEvent.CompilationCompleted::class, name = "COMPILATION_COMPLETED"),
  JsonSubTypes.Type(value = EvaluationEvent.TestCaseStarted::class, name = "TEST_CASE_STARTED"),
  JsonSubTypes.Type(value = EvaluationEvent.TestCaseCompleted::class, name = "TEST_CASE_COMPLETED"),
  JsonSubTypes.Type(value = EvaluationEvent.ExecutionCompleted::class, name = "EXECUTION_COMPLETED"),
  JsonSubTypes.Type(value = EvaluationEvent.ExecutionFailed::class, name = "EXECUTION_FAILED"),
  JsonSubTypes.Type(value = EvaluationEvent.ExecutionCancelled::class, name = "EXECUTION_CANCELLED"),
  JsonSubTypes.Type(value = EvaluationEvent.CriteriaEvaluationStarted::class, name = "CRITERIA_EVALUATION_STARTED"),
  JsonSubTypes.Type(value = EvaluationEvent.CriteriaEvaluationCompleted::class, name = "CRITERIA_EVALUATION_COMPLETED"),
  JsonSubTypes.Type(value = EvaluationEvent.CriteriaEvaluationFailed::class, name = "CRITERIA_EVALUATION_FAILED"),
)
sealed class EvaluationEvent {
  abstract val dispatcherId: String
  abstract val dispatchingType: EvaluationType
  abstract val sequenceNumber: Long
  abstract val occurredAt: Instant

  data class ExecutionStarted(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
  ) : EvaluationEvent()

  data class CompilationStarted(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
  ) : EvaluationEvent()

  data class CompilationCompleted(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
    val success: Boolean,
    val compilerOutput: String?,
  ) : EvaluationEvent()

  data class TestCaseStarted(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
    val testcaseId: String,
  ) : EvaluationEvent()

  data class TestCaseCompleted(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
    val testcaseId: String,
    val result: TestCaseExecutionResult,
  ) : EvaluationEvent()

  data class ExecutionCompleted(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
  ) : EvaluationEvent()

  data class ExecutionFailed(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
    val errorMessage: String,
  ) : EvaluationEvent()

  data class ExecutionCancelled(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
  ) : EvaluationEvent()

  /** Events of the LLM gateway, for the criteria part of a FINAL evaluation. */
  sealed class CriteriaEvaluationEvent : EvaluationEvent()

  data class CriteriaEvaluationStarted(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
  ) : CriteriaEvaluationEvent()

  data class CriteriaEvaluationCompleted(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
    val results: List<CriterionEvaluationResult>,
  ) : CriteriaEvaluationEvent()

  data class CriteriaEvaluationFailed(
    override val dispatcherId: String,
    override val dispatchingType: EvaluationType,
    override val sequenceNumber: Long,
    override val occurredAt: Instant,
    val errorMessage: String,
  ) : CriteriaEvaluationEvent()
}

/** Rating of one criterion, as the LLM gateway sends it. Maps to [io.correcta.evaluation.entities.CriterionResult]. */
data class CriterionEvaluationResult(
  val criterionId: String,
  /** From 0.00 (criterion not met) to 1.00 (fully met). */
  val rating: BigDecimal,
  val evidences: List<CriterionEvaluationEvidence>,
)

/** One piece of evidence for a rating. Maps to [io.correcta.evaluation.entities.CriterionEvidence]. */
data class CriterionEvaluationEvidence(
  val type: CriterionEvidenceType,
  /** Effect of the evidence on the rating, from -1.00 to 1.00. */
  val impact: BigDecimal,
  val comment: String,
  /** Gateway text, parsed with [io.correcta.evaluation.entities.SourcePosition.parse]. */
  val positions: List<String>,
)