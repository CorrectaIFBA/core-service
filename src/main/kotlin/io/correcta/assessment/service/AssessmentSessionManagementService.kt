package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentSessionEventType
import io.correcta.assessment.entities.AssessmentSessionState
import io.correcta.assessment.entities.AssessmentState
import io.correcta.assessment.models.request.SessionFilterRequest
import io.correcta.assessment.models.request.SessionTimeChangeRequest
import io.correcta.assessment.models.response.GetAssessmentSessionEventResponse
import io.correcta.assessment.models.response.GetAssessmentSessionResponse
import io.correcta.assessment.repositories.AssessmentSessionEventRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationExt.toPageRequest
import io.correcta.core.pagination.PaginationExt.toPagedResponse
import io.correcta.core.pagination.PaginationRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration

/**
 * Faculty side of the sessions of an assessment: following them and changing their time.
 * Reading needs faculty of the cohort; changing needs faculty of an active cohort.
 */
@Service
class AssessmentSessionManagementService(
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentSessionEventRepository: AssessmentSessionEventRepository,
  val assessmentAccessService: AssessmentAccessService,
  val assessmentSessionReader: AssessmentSessionReader,
  val assessmentSessionLifecycle: AssessmentSessionLifecycle,
  val assessmentQuestionResultService: AssessmentQuestionResultService,
  val clock: Clock,
) {

  /** Lists the sessions of the assessment, showing expiries that are due. */
  @Transactional(readOnly = true)
  fun getSessions(
    assessmentId: String,
    filter: SessionFilterRequest,
    pagination: PaginationRequest,
  ): PagedResponse<GetAssessmentSessionResponse> {
    assessmentSessionReader.assertCallerIsCohortFaculty(assessmentId)

    val pageRequest = pagination.toPageRequest(allowedSortFields = AssessmentSessionService.SESSION_SORT_FIELDS)
    val now = clock.instant()

    val sessions = filter.state
      ?.let { assessmentSessionRepository.findByAssessmentIdAndState(assessmentId, it, pageRequest) }
      ?: assessmentSessionRepository.findByAssessmentId(assessmentId, pageRequest)

    val canViewScoring = assessmentSessionReader.studentScoringVisibility(assessmentId)

    return sessions.toPagedResponse { session ->
      assessmentSessionLifecycle.showExpiryIfTimeRanOut(session, now)
      GetAssessmentSessionResponse.fromSession(session, now, canViewScoring(session.studentProfileId))
    }
  }

  /** Counts the sessions per state, including sessions that expired but are not yet stored as expired. */
  @Transactional(readOnly = true)
  fun countSessionsByState(assessmentId: String): Map<AssessmentSessionState, Long> {
    assessmentSessionReader.assertCallerIsCohortFaculty(assessmentId)

    val counts = AssessmentSessionState.entries.associateWith { 0L }.toMutableMap()

    assessmentSessionRepository.countByStateOfAssessment(assessmentId).forEach { counts[it.state] = it.total }

    val now = clock.instant()
    val runningSessions = assessmentSessionRepository.findByAssessmentIdAndState(assessmentId, AssessmentSessionState.IN_PROGRESS)

    for (session in runningSessions) {
      assessmentSessionLifecycle.showExpiryIfTimeRanOut(session, now)

      if (session.state.isFinal) {
        counts.merge(AssessmentSessionState.IN_PROGRESS, -1L, Long::plus)
        counts.merge(session.state, 1L, Long::plus)
      }
    }

    return counts
  }

  /** Returns one session of the assessment. */
  @Transactional(readOnly = true)
  fun getSession(assessmentId: String, sessionId: String): GetAssessmentSessionResponse {
    assessmentSessionReader.assertCallerIsCohortFaculty(assessmentId)

    val now = clock.instant()
    val session = assessmentSessionReader.findSessionOfAssessment(assessmentId, sessionId)

    assessmentSessionLifecycle.showExpiryIfTimeRanOut(session, now)

    return assessmentSessionReader.buildSessionResponse(session, now)
  }

  /** Lists the events of one session, oldest first. */
  @Transactional(readOnly = true)
  fun getSessionEvents(assessmentId: String, sessionId: String): List<GetAssessmentSessionEventResponse> {
    assessmentSessionReader.assertCallerIsCohortFaculty(assessmentId)
    assessmentSessionReader.findSessionOfAssessment(assessmentId, sessionId)

    return assessmentSessionEventRepository
      .findBySessionIdOrderByOccurredAtAsc(sessionId)
      .map(GetAssessmentSessionEventResponse::fromEvent)
  }

  /**
   * Reopens a finished session of a published assessment until now plus the extra minutes. The student's grades are
   * cleared only when the request asks for it.
   */
  @Transactional
  fun reopenSession(assessmentId: String, sessionId: String, request: SessionTimeChangeRequest): GetAssessmentSessionResponse {
    val assessment = assessmentAccessService.findManageableAssessment(assessmentId)
    val actorProfileId = assessmentAccessService.getAuthenticatedProfile().profileId
    val now = clock.instant()

    if (assessment.state != AssessmentState.PUBLISHED) {
      throw ConflictException("Publique a atividade para reabrir sessões.")
    }

    val session = assessmentSessionReader.lockSessionOfAssessment(assessmentId, sessionId)

    assessmentSessionLifecycle.expireIfTimeRanOut(session, now)

    if (!session.state.isFinal) {
      throw ConflictException("A sessão ainda está em andamento.")
    }

    session.state = AssessmentSessionState.IN_PROGRESS
    session.finishedAt = null
    session.expiresAt = now.plus(Duration.ofMinutes(request.extraMinutes!!.toLong()))
    session.lastHeartbeatAt = now

    assessmentSessionLifecycle.recordEvent(session, AssessmentSessionEventType.REOPENED, now, actorProfileId, buildTimeChangeDetail(request))

    if (request.clearGrades) assessmentQuestionResultService.clearStudentGrades(assessmentId, session.studentProfileId, actorProfileId)

    return assessmentSessionReader.buildSessionResponse(assessmentSessionRepository.saveAndFlush(session), now)
  }

  /** Moves the expiry of a running, time-limited session by the extra minutes. */
  @Transactional
  fun extendSession(assessmentId: String, sessionId: String, request: SessionTimeChangeRequest): GetAssessmentSessionResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)

    val actorProfileId = assessmentAccessService.getAuthenticatedProfile().profileId
    val now = clock.instant()
    val session = assessmentSessionReader.lockSessionOfAssessment(assessmentId, sessionId)

    assessmentSessionLifecycle.expireIfTimeRanOut(session, now)

    if (session.state.isFinal) {
      throw ConflictException("A sessão já foi finalizada. Reabra-a para dar mais tempo.")
    }

    val expiresAt = session.expiresAt
      ?: throw ConflictException("A sessão não tem limite de tempo.")

    session.expiresAt = expiresAt.plus(Duration.ofMinutes(request.extraMinutes!!.toLong()))

    assessmentSessionLifecycle.recordEvent(session, AssessmentSessionEventType.EXTENDED, now, actorProfileId, buildTimeChangeDetail(request))

    return assessmentSessionReader.buildSessionResponse(assessmentSessionRepository.saveAndFlush(session), now)
  }

  /** Finishes a running session as submitted, on behalf of faculty. */
  @Transactional
  fun closeSession(assessmentId: String, sessionId: String): GetAssessmentSessionResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)

    val actorProfileId = assessmentAccessService.getAuthenticatedProfile().profileId
    val now = clock.instant()
    val session = assessmentSessionReader.lockSessionOfAssessment(assessmentId, sessionId)

    assessmentSessionLifecycle.expireIfTimeRanOut(session, now)

    if (session.state.isFinal) {
      throw ConflictException("A sessão já foi finalizada.")
    }

    assessmentSessionLifecycle.finishSession(session, AssessmentSessionState.SUBMITTED, now, AssessmentSessionEventType.CLOSED_BY_FACULTY, actorProfileId)

    return assessmentSessionReader.buildSessionResponse(assessmentSessionRepository.saveAndFlush(session), now)
  }

  /** Event detail of a time change, for example `+10 min: Queda de energia`. */
  private fun buildTimeChangeDetail(request: SessionTimeChangeRequest): String {
    val reason = request.reason?.trim()?.takeIf(String::isNotEmpty)

    return listOfNotNull("+${request.extraMinutes} min", reason).joinToString(": ")
  }
}