package io.correcta.assessment.service

import io.correcta.assessment.api.SessionSubmissionStatusView
import io.correcta.assessment.entities.Assessment
import io.correcta.assessment.entities.AssessmentParameters
import io.correcta.assessment.entities.AssessmentSession
import io.correcta.assessment.entities.AssessmentSessionEventType
import io.correcta.assessment.entities.AssessmentSessionState
import io.correcta.assessment.entities.AssessmentState
import io.correcta.assessment.models.request.AssessmentParametersRequest
import io.correcta.assessment.models.request.SessionFilterRequest
import io.correcta.assessment.models.response.GetAssessmentSessionResponse
import io.correcta.assessment.models.response.GetAssessmentSessionSummaryResponse
import io.correcta.assessment.models.response.isLate
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.exceptions.ForbiddenException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationExt.toPageRequest
import io.correcta.core.pagination.PaginationExt.toPagedResponse
import io.correcta.core.pagination.PaginationRequest
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * The student's side of a session: start, heartbeats, delivery and listings, plus the system operations that
 * expire sessions. Faculty operations live in [AssessmentSessionManagementService].
 */
@Service
class AssessmentSessionService(
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentParametersRepository: AssessmentParametersRepository,
  val assessmentAccessService: AssessmentAccessService,
  val assessmentSessionReader: AssessmentSessionReader,
  val assessmentSessionLifecycle: AssessmentSessionLifecycle,
  val entityManager: EntityManager,
  val clock: Clock,
) {

  /** Returns the session of the caller in the assessment, storing its expiry when it is due. */
  @Transactional(noRollbackFor = [ConflictException::class])
  fun getMySession(assessmentId: String): GetAssessmentSessionResponse {
    val now = clock.instant()
    val session = assessmentSessionReader.lockOwnSession(assessmentId)

    assessmentSessionLifecycle.expireIfTimeRanOut(session, now)

    return assessmentSessionReader.buildSessionResponse(session, now)
  }

  /**
   * Starts the session of the caller, or resumes it. The second value is true when the session was created.
   *
   * The assessment row is locked so two first requests of the same student cannot both create a session.
   */
  @Transactional(noRollbackFor = [ConflictException::class])
  fun startSession(assessmentId: String): Pair<GetAssessmentSessionResponse, Boolean> {
    val (assessment, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    assertCanStartSession(membership)

    entityManager.refresh(assessment, LockModeType.PESSIMISTIC_WRITE)

    if (assessment.state != AssessmentState.PUBLISHED) {
      throw ConflictException("A atividade não está aberta para entregas.")
    }

    val now = clock.instant()
    val existingSession = assessmentSessionRepository.lockByAssessmentIdAndStudentProfileId(assessmentId, membership.profileId)

    if (existingSession != null) {
      return resumeSession(existingSession, now) to false
    }

    return createSession(assessment, membership.profileId, now) to true
  }

  /** Adds the time since the previous heartbeat to the open time. Gaps longer than one minute are not counted. */
  @Transactional(noRollbackFor = [ConflictException::class])
  fun recordHeartbeat(assessmentId: String): GetAssessmentSessionResponse {
    val now = clock.instant()
    val session = assessmentSessionReader.lockOwnSession(assessmentId)

    assessmentSessionLifecycle.expireIfTimeRanOut(session, now)

    if (!session.state.isFinal) {
      addOpenTimeSinceLastHeartbeat(session, now)
    }

    return assessmentSessionReader.buildSessionResponse(session, now)
  }

  /** Marks the session submitted at [deliveredAt], unless it already finished. Called for `session.delivered`. */
  @Transactional
  fun deliverSession(assessmentId: String, studentProfileId: String, deliveredAt: Instant) {
    val session = assessmentSessionRepository.lockByAssessmentIdAndStudentProfileId(assessmentId, studentProfileId)
      ?: throw NotFoundException("Sessão não encontrada.")

    assessmentSessionLifecycle.expireIfTimeRanOut(session, maxOf(deliveredAt, session.startedAt))

    if (session.state.isFinal) {
      return
    }

    assessmentSessionLifecycle.finishSession(session, AssessmentSessionState.SUBMITTED, deliveredAt, AssessmentSessionEventType.SUBMITTED)
  }

  /** Lists the sessions of the caller across all cohorts. */
  @Transactional(readOnly = true)
  fun getMySessions(filter: SessionFilterRequest, pagination: PaginationRequest): PagedResponse<GetAssessmentSessionResponse> {
    val profileId = assessmentAccessService.getAuthenticatedProfile().profileId
    val pageRequest = pagination.toPageRequest(allowedSortFields = SESSION_SORT_FIELDS)
    val now = clock.instant()

    val sessions = filter.state
      ?.let { assessmentSessionRepository.findByStudentProfileIdAndState(profileId, it, pageRequest) }
      ?: assessmentSessionRepository.findByStudentProfileId(profileId, pageRequest)

    return sessions.toPagedResponse { session ->
      assessmentSessionLifecycle.showExpiryIfTimeRanOut(session, now)
      assessmentSessionReader.buildSessionResponse(session, now)
    }
  }

  /** Returns the session summary of the caller for each of [assessmentIds] that has a session. */
  fun summarizeMySessions(assessmentIds: List<String>): Map<String, GetAssessmentSessionSummaryResponse> {
    if (assessmentIds.isEmpty()) return emptyMap()

    val profileId = assessmentAccessService.getAuthenticatedProfile().profileId
    val now = clock.instant()

    return assessmentSessionRepository
      .findByAssessmentIdInAndStudentProfileId(assessmentIds, profileId)
      .associate { session ->
        assessmentSessionLifecycle.showExpiryIfTimeRanOut(session, now)
        session.assessment.id!! to GetAssessmentSessionSummaryResponse.fromSession(session, now)
      }
  }

  /** Expires the running sessions of an assessment that is being archived. Runs in the caller's transaction. */
  fun expireRunningSessionsOfArchivedAssessment(assessment: Assessment) {
    val now = clock.instant()
    val runningSessions = assessmentSessionRepository.findByAssessmentIdAndState(assessment.id!!, AssessmentSessionState.IN_PROGRESS)

    for (runningSession in runningSessions) {
      val session = assessmentSessionRepository.lockById(runningSession.id!!) ?: continue

      assessmentSessionLifecycle.expireIfTimeRanOut(session, now)

      if (!session.state.isFinal) {
        assessmentSessionLifecycle.finishSession(session, AssessmentSessionState.EXPIRED, now, AssessmentSessionEventType.CLOSED_BY_ARCHIVE)
      }
    }
  }

  /** Stores the expiry of the session if its time ran out. Unknown sessions are ignored. */
  @Transactional
  fun expireSessionIfTimeRanOut(sessionId: String) {
    val session = assessmentSessionRepository.lockById(sessionId) ?: return

    assessmentSessionLifecycle.expireIfTimeRanOut(session, clock.instant())
  }

  /**
   * Tells whether the session accepts submissions: while running, and for a short grace time after it expires by time.
   *
   * Only shows the expiry, without changing the entity: other modules call this inside their own write transaction
   * ([io.correcta.assessment.api.AssessmentApi]), and a changed entity would be saved there without the EXPIRED
   * event and the `session.ended` message.
   */
  @Transactional(readOnly = true)
  fun getSubmissionStatus(assessmentId: String, studentProfileId: String): SessionSubmissionStatusView {
    val now = clock.instant()
    val session = assessmentSessionRepository.findByAssessmentIdAndStudentProfileId(assessmentId, studentProfileId)
      ?: throw NotFoundException("Sessão não encontrada.")

    val pendingExpiry = assessmentSessionLifecycle.findPendingExpiry(session, now)
    val state = if (pendingExpiry != null) AssessmentSessionState.EXPIRED else session.state
    val finishedAt = pendingExpiry ?: session.finishedAt

    return SessionSubmissionStatusView(
      sessionId = session.id!!,
      state = state.name,
      expiresAt = session.expiresAt?.toString(),
      finishedAt = finishedAt?.toString(),
      acceptsSubmissions = state == AssessmentSessionState.IN_PROGRESS || isWithinSubmissionGrace(session, state, finishedAt, now),
      late = session.isLate(now, finishedAt),
    )
  }

  private fun assertCanStartSession(membership: CohortMembershipView) {
    if (membership.isFaculty()) {
      throw ForbiddenException("Docentes não iniciam atividades.")
    }

    if (!membership.isCohortActive()) {
      throw ConflictException("A turma não está ativa.")
    }
  }

  private fun resumeSession(session: AssessmentSession, now: Instant): GetAssessmentSessionResponse {
    assessmentSessionLifecycle.expireIfTimeRanOut(session, now)

    if (session.state.isFinal) {
      throw ConflictException("Você já finalizou esta atividade.")
    }

    assessmentSessionLifecycle.recordEvent(session, AssessmentSessionEventType.RESUMED, now)
    addOpenTimeSinceLastHeartbeat(session, now)

    return assessmentSessionReader.buildSessionResponse(session, now)
  }

  /** Creates the session. It expires at the earliest of the time limit and, without late submissions, the due date. */
  private fun createSession(assessment: Assessment, studentProfileId: String, now: Instant): GetAssessmentSessionResponse {
    val parameters = assessmentParametersRepository.findByAssessmentId(assessment.id!!)
      ?: AssessmentParametersRequest().toAssessmentParameters(assessment)

    val closingDueDate = assessment.dueDate?.takeUnless { parameters.canBeSubmittedAfterDueDate }

    if (closingDueDate != null && now >= closingDueDate) {
      throw ConflictException("O prazo da atividade terminou.")
    }

    val session = assessmentSessionRepository.saveAndFlush(
      AssessmentSession(
        assessment = assessment,
        studentProfileId = studentProfileId,
        startedAt = now,
        expiresAt = calculateExpiresAt(parameters, closingDueDate, now),
        lastHeartbeatAt = now,
      ),
    )

    assessmentSessionLifecycle.recordEvent(session, AssessmentSessionEventType.STARTED, now)

    return assessmentSessionReader.buildSessionResponse(session, now)
  }

  private fun calculateExpiresAt(parameters: AssessmentParameters, closingDueDate: Instant?, now: Instant): Instant? = listOfNotNull(
    parameters.maximumTimeAllowed?.let { now.plus(Duration.ofMinutes(it.toLong())) },
    closingDueDate,
  ).minOrNull()

  private fun addOpenTimeSinceLastHeartbeat(session: AssessmentSession, now: Instant) {
    val gap = Duration.between(session.lastHeartbeatAt ?: session.startedAt, now)

    if (gap <= COUNTED_HEARTBEAT_GAP) {
      session.openSeconds += gap.seconds.toInt().coerceAtLeast(0)
    }

    session.lastHeartbeatAt = now
  }

  /** True for a session that expired by time no longer than [SUBMISSION_GRACE] ago. */
  private fun isWithinSubmissionGrace(
    session: AssessmentSession,
    state: AssessmentSessionState,
    finishedAt: Instant?,
    now: Instant,
  ): Boolean = state == AssessmentSessionState.EXPIRED &&
    finishedAt != null &&
    finishedAt == session.expiresAt &&
    !now.isAfter(finishedAt.plus(SUBMISSION_GRACE))

  companion object {
    /** Sort fields of the session listings. */
    val SESSION_SORT_FIELDS = setOf("startedAt", "finishedAt", "createdAt")

    private val COUNTED_HEARTBEAT_GAP: Duration = Duration.ofSeconds(60)
    private val SUBMISSION_GRACE: Duration = Duration.ofSeconds(5)
  }
}