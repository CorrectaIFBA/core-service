package io.correcta.assessment.entities

import jakarta.persistence.*
import org.hibernate.annotations.UuidGenerator
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.math.BigDecimal
import java.time.Instant

/** Score and faculty comment of one student question in one assessment. */
@Entity
@Table(
  schema = "assessment",
  name = "assessment_question_results",
  indexes = [
    Index(name = "idx_assessment_question_result_student_profile", columnList = "student_profile_id"),
  ],
  uniqueConstraints = [
    UniqueConstraint(
      name = "uk_assessment_result_question_student",
      columnNames = ["question_id", "student_profile_id"],
    ),
  ],
)
@EntityListeners(AuditingEntityListener::class)
class AssessmentQuestionResult(
  @Id
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  var id: String? = null,

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "question_id", nullable = false)
  var question: AssessmentQuestion,

  @Column(name = "student_profile_id", nullable = false, updatable = false)
  var studentProfileId: String,

  @Column(precision = 5, scale = 2)
  var score: BigDecimal? = null,

  @Column(columnDefinition = "TEXT")
  var comment: String? = null,

  @Column(name = "graded_by_profile_id")
  var gradedByProfileId: String? = null,

  var gradedAt: Instant? = null,

  @CreatedDate
  @Column(nullable = false, updatable = false)
  var createdAt: Instant? = null,

  @LastModifiedDate
  @Column(nullable = false)
  var updatedAt: Instant? = null,
)