package io.correcta.evaluation.entities

/** Kind of a [CriterionEvidence], as the LLM gateway sends it. */
enum class CriterionEvidenceType {
  POSITIVE,
  NEGATIVE,
  WARNING,
  INFO,
}