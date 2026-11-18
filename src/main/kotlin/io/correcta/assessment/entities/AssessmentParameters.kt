package io.correcta.assessment.entities

import jakarta.persistence.*
import org.hibernate.annotations.UuidGenerator
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.Instant

/** Rules of an assessment. [maximumTimeAllowed] is in minutes; null means no time limit. */
@Entity
@Table(
  schema = "assessment",
  name = "assessment_parameters",
  indexes = [
    Index(name = "idx_assessment_parameters_assessment", columnList = "assessment_id"),
  ],
)
@EntityListeners(AuditingEntityListener::class)
class AssessmentParameters(

  @Id
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  var id: String? = null,

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "assessment_id", nullable = false)
  var assessment: Assessment,

  @Column(nullable = false)
  var canBeSubmittedAfterDueDate: Boolean = false,

  @Column(nullable = true)
  var maximumTimeAllowed: Int? = null,

  @Column(nullable = false)
  var showCompilationErrors: Boolean = true,

  @Column(nullable = false)
  var canViewDefinitiveTestcaseScoringAfterSubmission: Boolean = true,

  /** Holds the test case score back from the student until every question of the attempt has a grade. */
  @Column(nullable = false)
  var showTestcaseScoringOnlyAfterGrading: Boolean = false,

  /** Whether the student sees the grades and comments faculty gave them. */
  @Column(nullable = false)
  var showAssignedGrades: Boolean = true,

  @CreatedDate
  @Column(nullable = false, updatable = false)
  var createdAt: Instant? = null,

  @LastModifiedDate
  @Column(nullable = false)
  var updatedAt: Instant? = null,
)