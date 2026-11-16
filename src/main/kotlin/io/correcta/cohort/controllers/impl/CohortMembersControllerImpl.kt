package io.correcta.cohort.controllers.impl

import io.correcta.cohort.controllers.CohortMembersController
import io.correcta.cohort.models.response.GetCohortMemberResponse
import io.correcta.cohort.service.CohortMembershipService
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationRequest
import org.springframework.web.bind.annotation.RestController

/** Delegates [CohortMembersController] calls to the service layer. */
@RestController
class CohortMembersControllerImpl(
  val cohortMembershipService: CohortMembershipService,
) : CohortMembersController {

  override fun getMembers(cohortId: String, pagination: PaginationRequest): PagedResponse<GetCohortMemberResponse> = cohortMembershipService.getMembers(cohortId, pagination)

  override fun getFaculty(cohortId: String, pagination: PaginationRequest): PagedResponse<GetCohortMemberResponse> = cohortMembershipService.getFaculty(cohortId, pagination)

  override fun removeMember(cohortId: String, profileId: String) {
    cohortMembershipService.removeMember(cohortId, profileId)
  }
}