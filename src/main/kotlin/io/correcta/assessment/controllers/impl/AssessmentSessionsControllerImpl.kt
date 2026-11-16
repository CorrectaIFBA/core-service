package io.correcta.assessment.controllers.impl

import io.correcta.assessment.controllers.AssessmentSessionsController
import io.correcta.assessment.entities.AssessmentSessionState
import io.correcta.assessment.models.request.SessionFilterRequest
import io.correcta.assessment.models.request.SessionRosterFilterRequest
import io.correcta.assessment.models.request.SessionTimeChangeRequest
import io.correcta.assessment.models.response.GetAssessmentSessionEventResponse
import io.correcta.assessment.models.response.GetAssessmentSessionResponse
import io.correcta.assessment.models.response.GetSessionRosterEntryResponse
import io.correcta.assessment.service.AssessmentSessionManagementService
import io.correcta.assessment.service.AssessmentSessionRosterService
import io.correcta.assessment.service.AssessmentSessionService
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * Thin HTTP layer: the student's own session goes to [AssessmentSessionService], the faculty view to
 * [AssessmentSessionManagementService] and [AssessmentSessionRosterService].
 */
@RestController
class AssessmentSessionsControllerImpl(
  val assessmentSessionService: AssessmentSessionService,
  val assessmentSessionManagementService: AssessmentSessionManagementService,
  val assessmentSessionRosterService: AssessmentSessionRosterService,
) : AssessmentSessionsController {

  override fun getMySession(assessmentId: String): GetAssessmentSessionResponse = assessmentSessionService.getMySession(assessmentId)

  override fun startSession(assessmentId: String): ResponseEntity<GetAssessmentSessionResponse> {
    val (session, created) = assessmentSessionService.startSession(assessmentId)

    return ResponseEntity.status(if (created) HttpStatus.CREATED else HttpStatus.OK).body(session)
  }

  override fun recordHeartbeat(assessmentId: String): GetAssessmentSessionResponse = assessmentSessionService.recordHeartbeat(assessmentId)

  override fun getSessions(
    assessmentId: String,
    filter: SessionFilterRequest,
    pagination: PaginationRequest,
  ): PagedResponse<GetAssessmentSessionResponse> = assessmentSessionManagementService.getSessions(assessmentId, filter, pagination)

  override fun getRoster(
    assessmentId: String,
    filter: SessionRosterFilterRequest,
    pagination: PaginationRequest,
  ): PagedResponse<GetSessionRosterEntryResponse> = assessmentSessionRosterService.getRoster(assessmentId, filter, pagination)

  override fun countSessionsByState(assessmentId: String): Map<AssessmentSessionState, Long> = assessmentSessionManagementService.countSessionsByState(assessmentId)

  override fun getSession(assessmentId: String, sessionId: String): GetAssessmentSessionResponse = assessmentSessionManagementService.getSession(assessmentId, sessionId)

  override fun getSessionEvents(assessmentId: String, sessionId: String): List<GetAssessmentSessionEventResponse> = assessmentSessionManagementService.getSessionEvents(assessmentId, sessionId)

  override fun reopenSession(
    assessmentId: String,
    sessionId: String,
    body: SessionTimeChangeRequest,
  ): GetAssessmentSessionResponse = assessmentSessionManagementService.reopenSession(assessmentId, sessionId, body)

  override fun extendSession(
    assessmentId: String,
    sessionId: String,
    body: SessionTimeChangeRequest,
  ): GetAssessmentSessionResponse = assessmentSessionManagementService.extendSession(assessmentId, sessionId, body)

  override fun closeSession(assessmentId: String, sessionId: String): GetAssessmentSessionResponse = assessmentSessionManagementService.closeSession(assessmentId, sessionId)
}