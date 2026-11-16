package io.correcta.identities.api

import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.identities.api.impl.IdentityProfileApiImpl
import io.correcta.identities.entities.InstitutionalProfileState
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.models.request.ProfileBatchLookupRequest
import io.correcta.identities.models.response.GetProfileLookupResponse
import io.correcta.identities.models.response.ProfileBatchLookupResponse
import io.correcta.identities.service.InstitutionalProfileService
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IdentityProfileApiImplTest {

  private val service = mockk<InstitutionalProfileService>()
  private val api = IdentityProfileApiImpl(service)

  private fun lookup(profileId: String) = GetProfileLookupResponse(
    profileId = profileId,
    personId = "person-$profileId",
    type = InstitutionalProfileType.STUDENT,
    state = InstitutionalProfileState.ACTIVE,
    profileActive = true,
    credentialActive = true,
    displayName = "Perfil",
    email = "$profileId@ifba.edu.br",
    login = profileId,
  )

  @Test
  fun `finds one profile and maps the enums to their names`() {
    every { service.getProfileLookup("p1") } returns lookup("p1")
    every { service.getProfileLookup("missing") } throws NotFoundException()

    assertEquals(ProfileView("p1", "person-p1", "STUDENT", "ACTIVE", true, true, "Perfil", "p1@ifba.edu.br", "p1"), api.findProfile("p1"))
    assertNull(api.findProfile("missing"))
  }

  @Test
  fun `finds profiles in batch without duplicates and skips empty lookups`() {
    every { service.lookupProfiles(ProfileBatchLookupRequest(listOf("a", "b"))) } returns ProfileBatchLookupResponse(listOf(lookup("a")), listOf("b"))

    assertEquals(setOf("a"), api.findProfiles(listOf("a", "b", "a")).keys)
    assertEquals(emptyMap(), api.findProfiles(emptyList()))
    verify(exactly = 1) { service.lookupProfiles(any()) }
  }

  @Test
  fun `searches with an optional profile type`() {
    every { service.searchProfileLookups("stu", InstitutionalProfileType.STUDENT, 10) } returns listOf(lookup("s"))
    every { service.searchProfileLookups("stu", null, 10) } returns emptyList()

    assertEquals(listOf("s"), api.searchProfiles("stu", "student", 10).map { it.profileId })
    assertEquals(emptyList(), api.searchProfiles("stu", null, 10))
    assertThrows<BadRequestException> { api.searchProfiles("stu", "ADMIN", 10) }
  }
}