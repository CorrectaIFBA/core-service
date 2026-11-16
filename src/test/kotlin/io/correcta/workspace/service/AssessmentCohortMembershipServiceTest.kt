package io.correcta.workspace.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentView
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.core.exceptions.NotFoundException
import io.correcta.workspace.service.Fixtures.ASSESSMENT_ID
import io.correcta.workspace.service.Fixtures.PROFILE_ID
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class AssessmentCohortMembershipServiceTest {

  private val cohortMembershipApi = mock(CohortMembershipApi::class.java)
  private val assessmentApi = mock(AssessmentApi::class.java)
  private val service = AssessmentCohortMembershipService(cohortMembershipApi, assessmentApi)

  private val membership = CohortMembershipView(COHORT_ID, "ACTIVE", PROFILE_ID, "FACULTY")

  private fun givenAssessment(cohortId: String?) {
    `when`(assessmentApi.findAssessment(ASSESSMENT_ID))
      .thenReturn(AssessmentView(ASSESSMENT_ID, cohortId, "owner", "PUBLISHED"))
  }

  @Test
  fun `exposes its dependencies`() {
    assertSame(cohortMembershipApi, service.cohortMembershipApi)
    assertSame(assessmentApi, service.assessmentApi)
  }

  @Test
  fun `returns the membership in the cohort of the assessment`() {
    givenAssessment(COHORT_ID)
    `when`(cohortMembershipApi.findCurrentMembership(COHORT_ID, PROFILE_ID)).thenReturn(membership)

    assertEquals(membership, service.findAssessmentCohortMembership(ASSESSMENT_ID, PROFILE_ID))
  }

  @Test
  fun `returns null when the profile is not a member of the cohort of the assessment`() {
    givenAssessment(COHORT_ID)
    `when`(cohortMembershipApi.findCurrentMembership(COHORT_ID, PROFILE_ID)).thenReturn(null)

    assertNull(service.findAssessmentCohortMembership(ASSESSMENT_ID, PROFILE_ID))
  }

  @Test
  fun `returns null without reading the membership when the assessment has no cohort`() {
    givenAssessment(cohortId = null)

    assertNull(service.findAssessmentCohortMembership(ASSESSMENT_ID, PROFILE_ID))
    verifyNoInteractions(cohortMembershipApi)
  }

  @Test
  fun `throws 404 when the assessment does not exist`() {
    `when`(assessmentApi.findAssessment(ASSESSMENT_ID)).thenReturn(null)

    val e = assertFailsWith<NotFoundException> { service.findAssessmentCohortMembership(ASSESSMENT_ID, PROFILE_ID) }

    assertContains(e.message, ASSESSMENT_ID)
    verifyNoInteractions(cohortMembershipApi)
  }

  companion object {
    private const val COHORT_ID = "c1"
  }
}