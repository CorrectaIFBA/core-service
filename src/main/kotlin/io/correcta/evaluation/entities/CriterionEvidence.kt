package io.correcta.evaluation.entities

import jakarta.persistence.*
import org.hibernate.annotations.BatchSize
import org.hibernate.annotations.UuidGenerator
import java.math.BigDecimal

/** One piece of evidence the LLM gateway gave for the rating of a [CriterionResult]. */
@Entity
@Table(
  schema = "evaluation",
  name = "criterion_evidences",
  indexes = [
    Index(name = "uk_criterion_evidence_result_ordinal", columnList = "criterion_result_id, ordinal", unique = true),
  ],
)
class CriterionEvidence(
  @Id
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  var id: String? = null,

  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "criterion_result_id", nullable = false, updatable = false)
  var criterionResult: CriterionResult,

  @Column(nullable = false, updatable = false)
  var ordinal: Int,

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  var type: CriterionEvidenceType,

  @Column(nullable = false, updatable = false, precision = 3, scale = 2)
  var impact: BigDecimal,

  @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
  var comment: String,

  @ElementCollection
  @CollectionTable(
    schema = "evaluation",
    name = "criterion_evidence_positions",
    joinColumns = [JoinColumn(name = "criterion_evidence_id", nullable = false)],
  )
  @OrderColumn(name = "ordinal")
  @BatchSize(size = 50)
  var positions: MutableList<SourcePosition> = mutableListOf(),
)