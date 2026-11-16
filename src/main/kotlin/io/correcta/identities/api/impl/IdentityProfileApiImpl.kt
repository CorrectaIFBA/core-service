package io.correcta.identities.api.impl

import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.identities.api.IdentityProfileApi
import io.correcta.identities.api.ProfileView
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.models.request.ProfileBatchLookupRequest
import io.correcta.identities.models.response.GetProfileLookupResponse
import io.correcta.identities.service.InstitutionalProfileService
import org.springframework.stereotype.Component

/** [IdentityProfileApi] backed by [InstitutionalProfileService]. No access check: the calling module checks access. */
@Component
class IdentityProfileApiImpl(
  private val institutionalProfileService: InstitutionalProfileService,
) : IdentityProfileApi {

  override fun findProfile(profileId: String): ProfileView? = try {
    institutionalProfileService.getProfileLookup(profileId).toView()
  } catch (exception: NotFoundException) {
    null
  }

  override fun findProfiles(profileIds: Collection<String>): Map<String, ProfileView> {
    if (profileIds.isEmpty()) return emptyMap()

    return institutionalProfileService.lookupProfiles(ProfileBatchLookupRequest(profileIds.distinct()))
      .profiles
      .map { it.toView() }
      .associateBy { it.profileId }
  }

  override fun searchProfiles(search: String, type: String?, size: Int): List<ProfileView> {
    val profileType = type?.let { name ->
      InstitutionalProfileType.entries.find { it.name.equals(name, ignoreCase = true) }
        ?: throw BadRequestException("Tipo de perfil inválido: $name.")
    }

    return institutionalProfileService.searchProfileLookups(search, profileType, size).map { it.toView() }
  }

  private fun GetProfileLookupResponse.toView() = ProfileView(
    profileId = profileId,
    personId = personId,
    type = type.name,
    state = state.name,
    profileActive = profileActive,
    credentialActive = credentialActive,
    displayName = displayName,
    email = email,
    login = login,
  )
}