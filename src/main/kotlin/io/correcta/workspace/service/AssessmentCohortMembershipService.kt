package io.correcta.workspace.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.core.exceptions.NotFoundException
import org.springframework.stereotype.Service

/** Membership of a profile in the cohort of an assessment, read from the assessment and cohort module APIs. */
@Service
class AssessmentCohortMembershipService(
  val cohortMembershipApi: CohortMembershipApi,
  val assessmentApi: AssessmentApi,
) {

  /**
   * Current membership of [profileId] in the cohort of [assessmentId], or null when the profile is not a member
   * or the assessment has no cohort. Throws [NotFoundException] (404) when the assessment does not exist.
   */
  fun findAssessmentCohortMembership(assessmentId: String, profileId: String): CohortMembershipView? {
    val cohortId = findAssessmentCohortId(assessmentId) ?: return null

    return cohortMembershipApi.findCurrentMembership(cohortId, profileId)
  }

  private fun findAssessmentCohortId(assessmentId: String): String? = (
    assessmentApi.findAssessment(assessmentId)
      ?: throw NotFoundException("Não foi possível encontrar a avaliação $assessmentId.")
    ).cohortId
}