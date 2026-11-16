package io.correcta.assessment.service

import io.correcta.assessment.api.SessionSubmissionStatusView
import io.correcta.assessment.api.messaging.SessionEndedMessage
import io.correcta.assessment.api.messaging.SessionMessaging
import io.correcta.assessment.entities.*
import io.correcta.assessment.models.request.AssessmentParametersRequest
import io.correcta.assessment.models.request.SessionFilterRequest
import io.correcta.assessment.models.request.SessionRosterFilterRequest
import io.correcta.assessment.models.request.SessionRosterGroup
import io.correcta.assessment.models.request.SessionTimeChangeRequest
import io.correcta.assessment.models.response.*
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentSessionEventRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.exceptions.ForbiddenException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.outbox.Outbox
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationExt.toPageRequest
import io.correcta.core.pagination.PaginationExt.toPagedResponse
import io.correcta.core.pagination.PaginationRequest
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.text.Normalizer
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Business rules of assessment sessions.
 *
 * A running session expires when the clock passes [AssessmentSession.expiresAt]. Write paths store the
 * expiry (`refresh`); read-only paths only show it in the response (`project`). Every end of a session
 * except a student delivery sends `session.ended` to workspace-service through the outbox.
 */
@Service
class AssessmentSessionService(
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentSessionEventRepository: AssessmentSessionEventRepository,
  val assessmentParametersRepository: AssessmentParametersRepository,
  val assessmentAccessService: AssessmentAccessService,
  val cohortMembershipApi: CohortMembershipApi,
  val entityManager: EntityManager,
  val clock: Clock,
  val outbox: Outbox,
) {

  /** Returns the session of the caller in the assessment. */
  @Transactional(noRollbackFor = [ConflictException::class])
  fun getMySession(assessmentId: String): GetAssessmentSessionResponse {
    val (_, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)
    val now = clock.instant()
    val session =
      assessmentSessionRepository.lockByAssessmentIdAndStudentProfileId(assessmentId, membership.profileId)
        ?: throw NotFoundException("Você ainda não iniciou esta atividade.")

    refresh(session, now)

    return respond(session, now)
  }

  /**
   * Starts the session of the caller, or resumes it. The second value is true when the session was created.
   *
   * The session expires at the earliest of the time limit and, without late submissions, the due date.
   */
  @Transactional(noRollbackFor = [ConflictException::class])
  fun startSession(assessmentId: String): Pair<GetAssessmentSessionResponse, Boolean> {
    val (assessment, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    if (membership.isFaculty()) {
      throw ForbiddenException("Docentes não iniciam atividades.")
    }

    if (!membership.isCohortActive()) {
      throw ConflictException("A turma não está ativa.")
    }

    entityManager.refresh(assessment, LockModeType.PESSIMISTIC_WRITE)

    if (assessment.state != AssessmentState.PUBLISHED) {
      throw ConflictException("A atividade não está aberta para entregas.")
    }

    val now = clock.instant()
    val existing =
      assessmentSessionRepository.lockByAssessmentIdAndStudentProfileId(assessmentId, membership.profileId)

    if (existing != null) {
      refresh(existing, now)

      if (existing.state.isFinal) {
        throw ConflictException("Você já finalizou esta atividade.")
      }

      record(existing, AssessmentSessionEventType.RESUMED, now)
      countTime(existing, now)

      return respond(existing, now) to false
    }

    val parameters = assessmentParametersRepository.findByAssessmentId(assessmentId)
      ?: AssessmentParametersRequest().toAssessmentParameters(assessment)

    val closingDueDate = assessment.dueDate?.takeUnless { parameters.canBeSubmittedAfterDueDate }

    if (closingDueDate != null && now >= closingDueDate) {
      throw ConflictException("O prazo da atividade terminou.")
    }

    val session = assessmentSessionRepository.saveAndFlush(
      AssessmentSession(
        assessment = assessment,
        studentProfileId = membership.profileId,
        startedAt = now,
        expiresAt = listOfNotNull(
          parameters.maximumTimeAllowed?.let { now.plus(Duration.ofMinutes(it.toLong())) },
          closingDueDate,
        ).minOrNull(),
        lastHeartbeatAt = now,
      ),
    )

    record(session, AssessmentSessionEventType.STARTED, now)

    return respond(session, now) to true
  }

  /**
   * Adds the time since the previous heartbeat to the open time. Gaps longer than one minute are not counted.
   */
  @Transactional(noRollbackFor = [ConflictException::class])
  fun heartbeat(assessmentId: String): GetAssessmentSessionResponse {
    val now = clock.instant()
    val session = lockOwnSession(assessmentId)

    refresh(session, now)

    if (session.state.isFinal) {
      return respond(session, now)
    }

    countTime(session, now)

    return respond(session, now)
  }

  /**
   * Marks the session submitted at [deliveredAt], unless it already finished. Called for `session.delivered`.
   */
  @Transactional
  fun deliverSession(assessmentId: String, studentProfileId: String, deliveredAt: Instant) {
    val session = assessmentSessionRepository.lockByAssessmentIdAndStudentProfileId(assessmentId, studentProfileId)
      ?: throw NotFoundException("Sessão não encontrada.")

    refresh(session, maxOf(deliveredAt, session.startedAt))

    if (session.state.isFinal) {
      return
    }

    finish(session, AssessmentSessionState.SUBMITTED, deliveredAt, AssessmentSessionEventType.SUBMITTED)
  }

  /** Lists the sessions of the caller across all cohorts. */
  @Transactional(readOnly = true)
  fun getMySessions(
    filter: SessionFilterRequest,
    pagination: PaginationRequest,
  ): PagedResponse<GetAssessmentSessionResponse> {
    val profileId = assessmentAccessService.getAuthenticatedProfile().profileId
    val pageRequest = pagination.toPageRequest(allowedSortFields = ALLOWED_SORT_FIELDS)
    val now = clock.instant()

    val sessions = filter.state
      ?.let { assessmentSessionRepository.findByStudentProfileIdAndState(profileId, it, pageRequest) }
      ?: assessmentSessionRepository.findByStudentProfileId(profileId, pageRequest)

    return sessions.toPagedResponse { session ->
      project(session, now)
      respond(session, now)
    }
  }

  /** Returns the session summary of the caller for each of [assessmentIds] that has a session. */
  fun summarizeMySessions(assessmentIds: List<String>): Map<String, GetAssessmentSessionSummaryResponse> {
    if (assessmentIds.isEmpty()) return emptyMap()

    val now = clock.instant()

    return assessmentSessionRepository
      .findByAssessmentIdInAndStudentProfileId(
        assessmentIds,
        assessmentAccessService.getAuthenticatedProfile().profileId,
      )
      .associate { session ->
        project(session, now)
        session.assessment.id!! to GetAssessmentSessionSummaryResponse.fromSession(session, now)
      }
  }

  /** Lists the sessions of the assessment. Faculty only. */
  @Transactional(readOnly = true)
  fun getSessions(
    assessmentId: String,
    filter: SessionFilterRequest,
    pagination: PaginationRequest,
  ): PagedResponse<GetAssessmentSessionResponse> {
    requireFacultyReader(assessmentId)

    val pageRequest = pagination.toPageRequest(allowedSortFields = ALLOWED_SORT_FIELDS)
    val now = clock.instant()

    val sessions = filter.state
      ?.let { assessmentSessionRepository.findByAssessmentIdAndState(assessmentId, it, pageRequest) }
      ?: assessmentSessionRepository.findByAssessmentId(assessmentId, pageRequest)

    val canView = canViewScoring(assessmentId)

    return sessions.toPagedResponse { session ->
      project(session, now)
      GetAssessmentSessionResponse.fromSession(session, now, canView)
    }
  }

  /**
   * Lists one group of the roster: every student of the cohort with the session, when there is one. Faculty only.
   *
   * Names live in the cohort and identity modules, so the search, the sort and the page are applied here, in memory. A cohort holds
   * tens of students, not thousands. Rows without the sorted value (students who did not start) always come last.
   */
  @Transactional(readOnly = true)
  fun getRoster(
    assessmentId: String,
    filter: SessionRosterFilterRequest,
    pagination: PaginationRequest,
  ): PagedResponse<GetSessionRosterEntryResponse> {
    requireFacultyReader(assessmentId)

    val sortBy = pagination.sortBy ?: DEFAULT_ROSTER_SORT
    val sortKey = ROSTER_SORT_KEYS[sortBy]
      ?: throw BadRequestException(
        "Não é possível ordenar por '$sortBy'. Campos permitidos: ${ROSTER_SORT_KEYS.keys.joinToString(", ")}",
      )
    val assessment = assessmentAccessService.findReadableAssessment(assessmentId)
    val now = clock.instant()
    val allSessions = assessmentSessionRepository.findByAssessmentId(assessmentId).onEach { project(it, now) }
    val sessions = allSessions.filter { (filter.group == SessionRosterGroup.FINISHED) == it.state.isFinal }
    val reopeningsBySessionId = assessmentSessionEventRepository
      .countByTypePerSessionOfAssessment(assessmentId, AssessmentSessionEventType.REOPENED)
      .associate { it.sessionId to it.total.toInt() }
    val roster = assessment.cohortId
      ?.let { cohortId -> cohortMembershipApi.findRoster(cohortId, sessions.map { it.studentProfileId }) }
      .orEmpty()
      .associateBy { it.profileId }
    val canView = canViewScoring(assessmentId)

    val started = sessions.map { session ->
      val person = roster[session.studentProfileId]

      GetSessionRosterEntryResponse(
        studentProfileId = session.studentProfileId,
        displayName = person?.displayName,
        currentMember = person?.current ?: false,
        attempt = 1 + (reopeningsBySessionId[session.id] ?: 0),
        elapsedSeconds = Duration.between(session.startedAt, session.finishedAt ?: now).seconds.coerceAtLeast(0),
        session = GetAssessmentSessionResponse.fromSession(session, now, canView),
      )
    }
    val startedProfileIds = allSessions.map { it.studentProfileId }.toSet()
    val notStarted = if (filter.group == SessionRosterGroup.OPEN) {
      roster.values
        .filter { it.current && it.role == STUDENT_ROLE && it.profileId !in startedProfileIds }
        .map { GetSessionRosterEntryResponse(it.profileId, it.displayName, true, 0, null, null) }
    } else {
      emptyList()
    }

    val term = filter.search?.trim()?.takeIf(String::isNotEmpty)?.let(::foldForSearch)
    val matching = (started + notStarted).filter { entry ->
      term == null || foldForSearch(entry.displayName.orEmpty()).contains(term)
    }

    return pageRoster(matching, sortBy, sortKey, pagination)
  }

  private fun pageRoster(
    entries: List<GetSessionRosterEntryResponse>,
    sortBy: String,
    sortKey: (GetSessionRosterEntryResponse) -> Comparable<*>?,
    pagination: PaginationRequest,
  ): PagedResponse<GetSessionRosterEntryResponse> {
    val descending = pagination.sortDirection.equals("desc", ignoreCase = true)
    val byName = compareBy<GetSessionRosterEntryResponse> { foldForSearch(it.displayName.orEmpty()) }
    // Only the present values follow the direction: empty rows stay at the end either way.
    val byKey = Comparator<GetSessionRosterEntryResponse> { first, second ->
      @Suppress("UNCHECKED_CAST")
      val firstKey = sortKey(first) as Comparable<Any>?
      val secondKey = sortKey(second)

      when {
        firstKey == null && secondKey == null -> 0
        firstKey == null -> 1
        secondKey == null -> -1
        descending -> -firstKey.compareTo(secondKey)
        else -> firstKey.compareTo(secondKey)
      }
    }
    val sorted = entries.sortedWith(byKey.then(byName))
    val totalPages = if (sorted.isEmpty()) 0 else (sorted.size + pagination.size - 1) / pagination.size

    return PagedResponse(
      content = sorted.drop(pagination.page * pagination.size).take(pagination.size),
      page = pagination.page,
      size = pagination.size,
      totalElements = sorted.size.toLong(),
      totalPages = totalPages,
      sortBy = sortBy,
      sortDirection = pagination.sortDirection.lowercase(),
    )
  }

  /**
   * Counts the sessions per state, including sessions that expired but are not yet stored as expired. Faculty only.
   */
  @Transactional(readOnly = true)
  fun countSessions(assessmentId: String): Map<AssessmentSessionState, Long> {
    requireFacultyReader(assessmentId)

    val counts = AssessmentSessionState.entries.associateWith { 0L }.toMutableMap()
    assessmentSessionRepository.countByStateOfAssessment(assessmentId).forEach { counts[it.state] = it.total }

    val now = clock.instant()

    assessmentSessionRepository.findByAssessmentIdAndState(assessmentId, AssessmentSessionState.IN_PROGRESS)
      .forEach { session ->
        project(session, now)
        if (session.state.isFinal) {
          counts.merge(AssessmentSessionState.IN_PROGRESS, -1L, Long::plus)
          counts.merge(session.state, 1L, Long::plus)
        }
      }

    return counts
  }

  /** Returns one session of the assessment. Faculty only. */
  @Transactional(readOnly = true)
  fun getSession(assessmentId: String, sessionId: String): GetAssessmentSessionResponse {
    requireFacultyReader(assessmentId)

    val now = clock.instant()
    val session = findSession(assessmentId, sessionId)

    project(session, now)

    return respond(session, now)
  }

  /** Lists the events of one session, oldest first. Faculty only. */
  @Transactional(readOnly = true)
  fun getSessionEvents(assessmentId: String, sessionId: String): List<GetAssessmentSessionEventResponse> {
    requireFacultyReader(assessmentId)
    findSession(assessmentId, sessionId)

    return assessmentSessionEventRepository
      .findBySessionIdOrderByOccurredAtAsc(sessionId)
      .map(GetAssessmentSessionEventResponse::fromEvent)
  }

  /** Reopens a finished session of a published assessment until now plus the extra minutes. */
  @Transactional
  fun reopenSession(
    assessmentId: String,
    sessionId: String,
    request: SessionTimeChangeRequest,
  ): GetAssessmentSessionResponse {
    val assessment = assessmentAccessService.findManageableAssessment(assessmentId)
    val actor = assessmentAccessService.getAuthenticatedProfile().profileId
    val now = clock.instant()

    if (assessment.state != AssessmentState.PUBLISHED) {
      throw ConflictException("Publique a atividade para reabrir sessões.")
    }

    val session = lockSession(assessmentId, sessionId)
    refresh(session, now)

    if (!session.state.isFinal) {
      throw ConflictException("A sessão ainda está em andamento.")
    }

    session.state = AssessmentSessionState.IN_PROGRESS
    session.finishedAt = null
    session.expiresAt = now.plus(Duration.ofMinutes(request.extraMinutes!!.toLong()))
    session.lastHeartbeatAt = now

    record(session, AssessmentSessionEventType.REOPENED, now, actor, timeChangeDetail(request))

    return respond(assessmentSessionRepository.saveAndFlush(session), now)
  }

  /** Moves the expiry of a running, time-limited session by the extra minutes. */
  @Transactional
  fun extendSession(
    assessmentId: String,
    sessionId: String,
    request: SessionTimeChangeRequest,
  ): GetAssessmentSessionResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)
    val actor = assessmentAccessService.getAuthenticatedProfile().profileId
    val now = clock.instant()

    val session = lockSession(assessmentId, sessionId)
    refresh(session, now)

    if (session.state.isFinal) {
      throw ConflictException("A sessão já foi finalizada. Reabra-a para dar mais tempo.")
    }

    val expiresAt = session.expiresAt
      ?: throw ConflictException("A sessão não tem limite de tempo.")

    session.expiresAt = expiresAt.plus(Duration.ofMinutes(request.extraMinutes!!.toLong()))
    record(session, AssessmentSessionEventType.EXTENDED, now, actor, timeChangeDetail(request))

    return respond(assessmentSessionRepository.saveAndFlush(session), now)
  }

  /** Finishes a running session as submitted, on behalf of faculty. */
  @Transactional
  fun closeSession(assessmentId: String, sessionId: String): GetAssessmentSessionResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)
    val actor = assessmentAccessService.getAuthenticatedProfile().profileId
    val now = clock.instant()

    val session = lockSession(assessmentId, sessionId)
    refresh(session, now)

    if (session.state.isFinal) {
      throw ConflictException("A sessão já foi finalizada.")
    }

    finish(session, AssessmentSessionState.SUBMITTED, now, AssessmentSessionEventType.CLOSED_BY_FACULTY, actor)

    return respond(assessmentSessionRepository.saveAndFlush(session), now)
  }

  /**
   * Expires the running sessions of an assessment that is being archived. Runs in the caller transaction.
   */
  fun finishSessionsOnArchive(assessment: Assessment) {
    val now = clock.instant()

    assessmentSessionRepository.findByAssessmentIdAndState(assessment.id!!, AssessmentSessionState.IN_PROGRESS)
      .forEach {
        val session = assessmentSessionRepository.lockById(it.id!!) ?: return@forEach

        refresh(session, now)

        if (!session.state.isFinal) {
          finish(session, AssessmentSessionState.EXPIRED, now, AssessmentSessionEventType.CLOSED_BY_ARCHIVE)
        }
      }
  }

  /** Stores the expiry of the session if its time ran out. */
  @Transactional
  fun refreshSession(sessionId: String) {
    val session = assessmentSessionRepository.lockById(sessionId) ?: return

    refresh(session, clock.instant())
  }

  /**
   * Tells whether the session accepts submissions: while running, and for a short grace time after it expires by time.
   */
  @Transactional(readOnly = true)
  fun getSubmissionStatus(assessmentId: String, studentProfileId: String): SessionSubmissionStatusView {
    val now = clock.instant()
    val session = assessmentSessionRepository.findByAssessmentIdAndStudentProfileId(assessmentId, studentProfileId)
      ?: throw NotFoundException("Sessão não encontrada.")

    // Projects the expiry without changing the entity: other modules call this inside their own write
    // transaction (io.correcta.assessment.api.AssessmentApi), and a changed entity would be saved there, without
    // the EXPIRED event and the session.ended message.
    val pendingExpiry = pendingExpiry(session, now)
    val state = if (pendingExpiry != null) AssessmentSessionState.EXPIRED else session.state
    val finishedAt = pendingExpiry ?: session.finishedAt
    val withinGrace = state == AssessmentSessionState.EXPIRED &&
      finishedAt != null && finishedAt == session.expiresAt &&
      !now.isAfter(finishedAt.plus(SUBMISSION_GRACE))

    return SessionSubmissionStatusView(
      sessionId = session.id!!,
      state = state.name,
      expiresAt = session.expiresAt?.toString(),
      finishedAt = finishedAt?.toString(),
      acceptsSubmissions = state == AssessmentSessionState.IN_PROGRESS || withinGrace,
      late = session.isLate(now, finishedAt),
    )
  }

  private fun refresh(session: AssessmentSession, now: Instant) {
    val at = pendingExpiry(session, now) ?: return

    finish(session, AssessmentSessionState.EXPIRED, at, AssessmentSessionEventType.EXPIRED)
  }

  private fun project(session: AssessmentSession, now: Instant) {
    val at = pendingExpiry(session, now) ?: return

    session.state = AssessmentSessionState.EXPIRED
    session.finishedAt = at
  }

  private fun pendingExpiry(session: AssessmentSession, now: Instant): Instant? {
    if (session.state.isFinal) return null

    return session.expiresAt?.takeIf { now > it }
  }

  private fun finish(
    session: AssessmentSession,
    state: AssessmentSessionState,
    at: Instant,
    eventType: AssessmentSessionEventType,
    actorProfileId: String? = null,
  ) {
    session.state = state
    session.finishedAt = at

    record(session, eventType, at, actorProfileId)

    if (eventType != AssessmentSessionEventType.SUBMITTED) {
      outbox.enqueue(
        SessionMessaging.EXCHANGE,
        SessionMessaging.SESSION_ENDED_KEY,
        SessionEndedMessage(
          sessionId = session.id!!,
          assessmentId = session.assessment.id!!,
          studentProfileId = session.studentProfileId,
          state = state.name,
          reason = eventType.name,
          endedAt = at.toString(),
        ),
      )
    }
  }

  private fun countTime(session: AssessmentSession, now: Instant) {
    val gap = Duration.between(session.lastHeartbeatAt ?: session.startedAt, now)

    if (gap <= COUNTED_GAP) {
      session.openSeconds += gap.seconds.toInt().coerceAtLeast(0)
    }

    session.lastHeartbeatAt = now
  }

  private fun record(
    session: AssessmentSession,
    type: AssessmentSessionEventType,
    at: Instant,
    actorProfileId: String? = null,
    detail: String? = null,
  ) {
    assessmentSessionEventRepository.save(
      AssessmentSessionEvent(
        session = session,
        type = type,
        occurredAt = at,
        receivedAt = clock.instant(),
        actorProfileId = actorProfileId,
        detail = detail,
      ),
    )
  }

  private fun timeChangeDetail(request: SessionTimeChangeRequest): String {
    val reason = request.reason?.trim()?.takeIf(String::isNotEmpty)

    return listOfNotNull("+${request.extraMinutes} min", reason).joinToString(": ")
  }

  private fun lockOwnSession(assessmentId: String): AssessmentSession {
    val (_, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    return assessmentSessionRepository.lockByAssessmentIdAndStudentProfileId(assessmentId, membership.profileId)
      ?: throw NotFoundException("Você ainda não iniciou esta atividade.")
  }

  private fun lockSession(assessmentId: String, sessionId: String): AssessmentSession = assessmentSessionRepository.lockByIdAndAssessmentId(sessionId, assessmentId)
    ?: throw NotFoundException("Sessão não encontrada.")

  private fun findSession(assessmentId: String, sessionId: String): AssessmentSession = assessmentSessionRepository.findByIdAndAssessmentId(sessionId, assessmentId)
    ?: throw NotFoundException("Sessão não encontrada.")

  private fun requireFacultyReader(assessmentId: String) {
    val (_, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    if (!membership.isFaculty()) {
      throw ForbiddenException("Apenas docentes da turma podem acompanhar as sessões.")
    }
  }

  private fun respond(session: AssessmentSession, now: Instant): GetAssessmentSessionResponse = GetAssessmentSessionResponse.fromSession(session, now, canViewScoring(session.assessment.id!!))

  private fun canViewScoring(assessmentId: String): Boolean = assessmentParametersRepository.findByAssessmentId(assessmentId)
    ?.canViewDefinitiveTestcaseScoringAfterSubmission
    ?: true

  companion object {
    private val ALLOWED_SORT_FIELDS = setOf("startedAt", "finishedAt", "createdAt")
    private const val STUDENT_ROLE = "STUDENT"

    private const val DEFAULT_ROSTER_SORT = "startedAt"

    /** Roster sort fields. */
    private val ROSTER_SORT_KEYS: Map<String, (GetSessionRosterEntryResponse) -> Comparable<*>?> = mapOf(
      "name" to { entry -> entry.displayName?.let(::foldForSearch) },
      "startedAt" to { entry -> entry.session?.startedAt },
      "finishedAt" to { entry -> entry.session?.finishedAt },
      "elapsedSeconds" to { entry -> entry.elapsedSeconds },
      "openSeconds" to { entry -> entry.session?.openSeconds },
      "attempt" to { entry -> entry.attempt.takeIf { it > 0 } },
    )

    /** Lowercase text without accents, so "joao" finds "João". */
    private fun foldForSearch(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
      .replace(Regex("\\p{M}+"), "")
      .lowercase()

    private val COUNTED_GAP: Duration = Duration.ofSeconds(60)
    private val SUBMISSION_GRACE: Duration = Duration.ofSeconds(5)
  }
}