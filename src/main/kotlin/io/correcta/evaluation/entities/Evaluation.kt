package io.correcta.evaluation.entities

import jakarta.persistence.*
import org.hibernate.annotations.BatchSize
import org.hibernate.annotations.UuidGenerator
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.Instant
import java.util.UUID

/**
 * FINAL evaluation of one submission: whether the code compiled, how each test case ended and how each criterion was rated.
 * Each part goes out under its own dispatcher id, which the worker or the LLM gateway echoes back; a re-evaluation of a part
 * gives it a new one, so late events of the earlier run find nothing to change.
 */
@Entity
@Table(
  schema = "evaluation",
  name = "evaluations",
  indexes = [
    Index(name = "uk_evaluations_submission_id", columnList = "submission_id", unique = true),
    Index(name = "idx_evaluations_assessment_student", columnList = "assessment_id, student_profile_id"),
  ],
)
@EntityListeners(AuditingEntityListener::class)
class Evaluation(
  @Id @UuidGenerator(style = UuidGenerator.Style.TIME)
  var id: String? = null,

  @Column(name = "submission_id", nullable = false, updatable = false)
  var submissionId: String,

  @Column(name = "workspace_id", nullable = false, updatable = false)
  var workspaceId: String,

  @Column(name = "assessment_id", nullable = false, updatable = false)
  var assessmentId: String,

  @Column(name = "question_id", nullable = false, updatable = false)
  var questionId: String,

  @Column(name = "student_profile_id", nullable = false, updatable = false)
  var studentProfileId: String,

  /** Draft revision of the submission; the highest one per question is the latest submission. */
  @Column(nullable = false, updatable = false)
  var revision: Long,

  /** Dispatcher id of the current test case run. */
  @Column(name = "test_case_dispatch_id", nullable = false, unique = true)
  var testCaseDispatchId: String = UUID.randomUUID().toString(),

  /** Dispatcher id of the current criteria rating. */
  @Column(name = "criteria_dispatch_id", nullable = false, unique = true)
  var criteriaDispatchId: String = UUID.randomUUID().toString(),

  /** Overall status, combined from [testCaseEvaluationStatus] and [criteriaEvaluationStatus] by `refreshStatus`. */
  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  var status: EvaluationStatus,

  /** Status of the test case run by evaluation-worker. */
  @Enumerated(EnumType.STRING)
  @Column(name = "test_case_evaluation_status", nullable = false)
  var testCaseEvaluationStatus: EvaluationStatus,

  /** Status of the criteria rating by the LLM gateway. [EvaluationStatus.SKIPPED] when the question had no criteria, or the evaluation predates them. */
  @Enumerated(EnumType.STRING)
  @Column(name = "criteria_evaluation_status", nullable = false)
  var criteriaEvaluationStatus: EvaluationStatus,

  @Column(name = "compilation_succeeded")
  var compilationSucceeded: Boolean? = null,

  @Column(name = "compilation_message", columnDefinition = "TEXT")
  var compilationMessage: String? = null,

  @Column(name = "error_message", columnDefinition = "TEXT")
  var errorMessage: String? = null,

  /** Sequence number of the last worker event applied, to skip redelivered events. */
  @Column(name = "last_sequence_number")
  var lastSequenceNumber: Long? = null,

  /** Why the LLM gateway could not rate the criteria. Kept apart from [errorMessage], which the worker sets. */
  @Column(name = "criteria_error_message", columnDefinition = "TEXT")
  var criteriaErrorMessage: String? = null,

  /** Sequence number of the last LLM gateway event applied. The gateway numbers its events apart from the worker. */
  @Column(name = "criteria_last_sequence_number")
  var criteriaLastSequenceNumber: Long? = null,

  @OneToMany(mappedBy = "evaluation", cascade = [CascadeType.ALL], orphanRemoval = true)
  @OrderBy("position ASC")
  var testCaseResults: MutableList<TestCaseResult> = mutableListOf(),

  /** Loaded lazily in batches: a second List in an entity graph next to [testCaseResults] would fail (MultipleBagFetchException). */
  @OneToMany(mappedBy = "evaluation", cascade = [CascadeType.ALL], orphanRemoval = true)
  @BatchSize(size = 50)
  var criterionResults: MutableList<CriterionResult> = mutableListOf(),

  @CreatedDate
  @Column(nullable = false, updatable = false)
  var createdAt: Instant? = null,

  @LastModifiedDate
  @Column(nullable = false)
  var updatedAt: Instant? = null,
)