package io.correcta.assessment.entities

import jakarta.persistence.*
import org.hibernate.annotations.UuidGenerator
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.Instant

/** Specific requirement for the question, used in the LLM evaluation. */
@Entity
@Table(
  schema = "assessment",
  name = "assessment_question_criteria",
)
@EntityListeners(AuditingEntityListener::class)
class AssessmentQuestionCriterion(
  @Id
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  var id: String? = null,

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "assessment_question_id", nullable = false)
  var question: AssessmentQuestion,

  @Column(nullable = false, columnDefinition = "TEXT")
  var title: String,

  @Column(nullable = false, columnDefinition = "TEXT")
  var description: String,

  @Column(nullable = false)
  var weight: Double,

  @CreatedDate
  @Column(nullable = false, updatable = false)
  var createdAt: Instant? = null,

  @LastModifiedDate
  @Column(nullable = false)
  var updatedAt: Instant? = null,
)