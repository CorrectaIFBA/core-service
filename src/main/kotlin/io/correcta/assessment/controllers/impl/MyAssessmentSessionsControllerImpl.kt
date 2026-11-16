package io.correcta.assessment.controllers.impl

import io.correcta.assessment.controllers.MyAssessmentSessionsController
import io.correcta.assessment.models.request.SessionFilterRequest
import io.correcta.assessment.models.response.GetAssessmentSessionResponse
import io.correcta.assessment.service.AssessmentSessionService
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationRequest
import org.springframework.web.bind.annotation.RestController

/** Delegates [MyAssessmentSessionsController] to [AssessmentSessionService]. */
@RestController
class MyAssessmentSessionsControllerImpl(
  val assessmentSessionService: AssessmentSessionService,
) : MyAssessmentSessionsController {

  override fun getMySessions(
    filter: SessionFilterRequest,
    pagination: PaginationRequest,
  ): PagedResponse<GetAssessmentSessionResponse> = assessmentSessionService.getMySessions(filter, pagination)
}