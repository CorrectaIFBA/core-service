package io.correcta.assessment.entities

import jakarta.persistence.*
import org.hibernate.annotations.UuidGenerator
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.math.BigDecimal
import java.time.Instant

/** Score and faculty comment of one student question in one assessment. */
@Entity
@Table(
  schema = "assessment",
  name = "assessment_question_result_logs",
  indexes = [
    Index(name = "idx_assessment_question_result_log_result", columnList = "result_id"),
  ],
)
@EntityListeners(AuditingEntityListener::class)
class AssessmentQuestionResultLog(
  @Id
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  var id: String? = null,

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "result_id", nullable = false, updatable = false)
  var result: AssessmentQuestionResult,

  @Column(precision = 5, scale = 2, updatable = false)
  var score: BigDecimal? = null,

  @Column(columnDefinition = "TEXT", updatable = false)
  var comment: String? = null,

  @Column(name = "updated_by_profile_id", updatable = false)
  var updatedByProfileId: String? = null,

  @CreatedDate
  @Column(nullable = false, updatable = false)
  var createdAt: Instant? = null,
)