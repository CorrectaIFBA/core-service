package io.correcta.assessment.api

/** Cohort and owner of an assessment. */
data class AssessmentView(
  val id: String,
  val cohortId: String?,
  val ownerProfileId: String,
  /** `DRAFT`, `PUBLISHED` or `ARCHIVED`. */
  val state: String,
  /** Whether students see their test case score once the attempt ended (`canViewDefinitiveTestcaseScoringAfterSubmission`). */
  val studentsSeeScore: Boolean = true,
)