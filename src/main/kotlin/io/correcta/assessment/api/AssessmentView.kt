package io.correcta.assessment.api

/** Cohort and owner of an assessment. */
data class AssessmentView(
  val id: String,
  val cohortId: String?,
  val ownerProfileId: String,
  /** `DRAFT`, `PUBLISHED` or `ARCHIVED`. */
  val state: String,
  /**
   * Whether students see their test case score once the attempt ended (`canViewDefinitiveTestcaseScoringAfterSubmission`).
   * False when the score waits for grades the students never see (`showAssignedGrades` off).
   */
  val studentsSeeScore: Boolean = true,
  /** Whether the test case score waits until every question of the attempt has a grade (`showTestcaseScoringOnlyAfterGrading`). */
  val scoringWaitsForGrades: Boolean = false,
)