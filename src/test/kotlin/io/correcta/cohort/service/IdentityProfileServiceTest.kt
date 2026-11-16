package io.correcta.cohort.service

import io.correcta.cohort.support.Fixtures
import io.correcta.identities.api.IdentityProfileApi
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IdentityProfileServiceTest {

  private val identityProfileApi = mock<IdentityProfileApi>()
  private val service = IdentityProfileService(identityProfileApi)

  @Test
  fun `reads the profiles from the identity module`() {
    whenever(identityProfileApi.findProfile("student")).doReturn(Fixtures.profile())
    whenever(identityProfileApi.findProfiles(listOf("a", "b"))).doReturn(mapOf("a" to Fixtures.profile("a")))
    whenever(identityProfileApi.searchProfiles("stu", "STUDENT", 10)).doReturn(listOf(Fixtures.profile()))

    assertEquals("student", service.findProfile("student")!!.profileId)
    assertNull(service.findProfile("missing"))
    assertEquals(setOf("a"), service.findProfiles(listOf("a", "b")).keys)
    assertEquals(1, service.searchProfiles("stu", "STUDENT", 10).size)
  }
}