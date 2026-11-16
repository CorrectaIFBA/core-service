package io.correcta.evaluation.entities

import jakarta.persistence.*
import org.hibernate.annotations.UuidGenerator
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.Instant

/**
 * FINAL evaluation of one submission: whether the code compiled and how each test case ended.
 * Its id is the dispatcher id the worker echoes back in every event.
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

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  var status: EvaluationStatus,

  @Column(name = "compilation_succeeded")
  var compilationSucceeded: Boolean? = null,

  @Column(name = "compilation_message", columnDefinition = "TEXT")
  var compilationMessage: String? = null,

  @Column(name = "error_message", columnDefinition = "TEXT")
  var errorMessage: String? = null,

  /** Sequence number of the last event applied, to skip redelivered events. */
  @Column(name = "last_sequence_number")
  var lastSequenceNumber: Long? = null,

  @OneToMany(mappedBy = "evaluation", cascade = [CascadeType.ALL], orphanRemoval = true)
  @OrderBy("position ASC")
  var testCaseResults: MutableList<TestCaseResult> = mutableListOf(),

  @CreatedDate
  @Column(nullable = false, updatable = false)
  var createdAt: Instant? = null,

  @LastModifiedDate
  @Column(nullable = false)
  var updatedAt: Instant? = null,
)