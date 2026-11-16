package io.correcta.cohort.api

import io.correcta.cohort.api.impl.CohortMembershipApiImpl
import io.correcta.cohort.entities.CohortRole
import io.correcta.cohort.entities.CohortState
import io.correcta.cohort.repositories.CohortMembershipRepository
import io.correcta.cohort.service.IdentityProfileService
import io.correcta.cohort.support.Fixtures
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CohortMembershipApiImplTest {

  private val repository = mock<CohortMembershipRepository>()
  private val api = CohortMembershipApiImpl(repository, mock<IdentityProfileService>())

  @Test
  fun `returns the current membership as a view`() {
    val cohort = Fixtures.cohort()
    whenever(repository.findByCohortIdAndProfileIdAndLeftAtIsNull("cohort-1", "student")).doReturn(Fixtures.membership(cohort))

    val view = api.findCurrentMembership("cohort-1", "student")!!

    assertEquals(CohortMembershipView(cohort.id!!, cohort.state.name, "student", CohortRole.STUDENT.name), view)
  }

  @Test
  fun `returns null when the profile is not a current member`() {
    assertNull(api.findCurrentMembership("cohort-1", "stranger"))
  }

  @Test
  fun `the view tells the role and the cohort state`() {
    assertTrue(CohortMembershipView("c", CohortState.ACTIVE.name, "p", CohortRole.FACULTY.name).isFaculty())
    assertTrue(CohortMembershipView("c", CohortState.ACTIVE.name, "p", CohortRole.FACULTY.name).isCohortActive())
    assertFalse(CohortMembershipView("c", CohortState.ARCHIVED.name, "p", CohortRole.STUDENT.name).isFaculty())
    assertFalse(CohortMembershipView("c", CohortState.ARCHIVED.name, "p", CohortRole.STUDENT.name).isCohortActive())
  }
}