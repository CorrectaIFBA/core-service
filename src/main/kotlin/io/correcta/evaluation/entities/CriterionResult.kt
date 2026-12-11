package io.correcta.evaluation.entities

import jakarta.persistence.*
import org.hibernate.annotations.BatchSize
import org.hibernate.annotations.UuidGenerator
import java.math.BigDecimal
import java.time.Instant

/**
 * Result of one assessment criterion in a FINAL evaluation, as rated by the LLM gateway.
 * Title, description and weight are copied at dispatch, so later edits to the criterion do not change past results.
 */
@Entity
@Table(
  schema = "evaluation",
  name = "criterion_results",
  indexes = [
    Index(name = "idx_criterion_result_evaluation", columnList = "evaluation_id"),
    Index(name = "uk_criterion_result_evaluation_criterion", columnList = "evaluation_id, criterion_id", unique = true),
  ],
)
class CriterionResult(
  @Id
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  var id: String? = null,

  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "evaluation_id", nullable = false, updatable = false)
  var evaluation: Evaluation,

  @Column(name = "criterion_id", nullable = false, updatable = false)
  var criterionId: String,

  @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
  var title: String,

  @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
  var description: String,

  @Column(nullable = false, updatable = false)
  var weight: Double,

  @Column(precision = 3, scale = 2)
  var rating: BigDecimal? = null,

  @OneToMany(mappedBy = "criterionResult", cascade = [CascadeType.ALL], orphanRemoval = true)
  @OrderBy("ordinal ASC")
  @BatchSize(size = 50)
  var evidences: MutableList<CriterionEvidence> = mutableListOf(),

  var completedAt: Instant? = null,
)