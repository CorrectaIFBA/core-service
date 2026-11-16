package io.correcta.cohort.api.impl

import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.cohort.api.CohortRosterEntryView
import io.correcta.cohort.entities.CohortRole
import io.correcta.cohort.repositories.CohortMembershipRepository
import io.correcta.cohort.service.IdentityProfileService
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/** [CohortMembershipApi] backed by the cohort repositories. No access check: the calling module checks access. */
@Component
class CohortMembershipApiImpl(
  private val cohortMembershipRepository: CohortMembershipRepository,
  private val identityProfileService: IdentityProfileService,
) : CohortMembershipApi {

  @Transactional(readOnly = true)
  override fun findCurrentMembership(cohortId: String, profileId: String): CohortMembershipView? = cohortMembershipRepository
    .findByCohortIdAndProfileIdAndLeftAtIsNull(cohortId, profileId)
    ?.let {
      CohortMembershipView(
        cohortId = it.cohort.id!!,
        cohortStatus = it.cohort.state.name,
        profileId = it.profileId,
        role = it.role.name,
      )
    }

  @Transactional(readOnly = true)
  override fun findRoster(cohortId: String, extraProfileIds: Collection<String>): List<CohortRosterEntryView> {
    val students = cohortMembershipRepository.findByCohortIdAndRoleAndLeftAtIsNull(cohortId, CohortRole.STUDENT)
    val extras = extraProfileIds.distinct().takeIf { it.isNotEmpty() }
      ?.let { cohortMembershipRepository.findByCohortIdAndProfileIdIn(cohortId, it) }
      .orEmpty()
    val membershipsByProfileId = (students + extras).associateBy { it.profileId }
    val profileIds = (students.map { it.profileId } + extraProfileIds).distinct()
    val profilesById = identityProfileService.findProfiles(profileIds)

    return profileIds.map { profileId ->
      val membership = membershipsByProfileId[profileId]

      CohortRosterEntryView(
        profileId = profileId,
        displayName = profilesById[profileId]?.displayName,
        role = membership?.role?.name,
        current = membership != null && membership.leftAt == null,
      )
    }
  }
}