package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentSession
import io.correcta.assessment.entities.AssessmentSessionEventType
import io.correcta.assessment.models.request.SessionRosterFilterRequest
import io.correcta.assessment.models.request.SessionRosterGroup
import io.correcta.assessment.models.response.GetAssessmentSessionResponse
import io.correcta.assessment.models.response.GetSessionRosterEntryResponse
import io.correcta.assessment.repositories.AssessmentSessionEventRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortRosterEntryView
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.text.Normalizer
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Roster of an assessment: every student of the cohort with the session, when there is one. Faculty only.
 *
 * Names live in the cohort and identity modules, so the search, the sort and the page are applied here, in memory.
 * A cohort holds tens of students, not thousands.
 */
@Service
class AssessmentSessionRosterService(
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentSessionEventRepository: AssessmentSessionEventRepository,
  val assessmentAccessService: AssessmentAccessService,
  val assessmentSessionReader: AssessmentSessionReader,
  val assessmentSessionLifecycle: AssessmentSessionLifecycle,
  val cohortMembershipApi: CohortMembershipApi,
  val clock: Clock,
) {

  /**
   * Lists one group of the roster: finished sessions, or running sessions with the students who did not start.
   * Rows without the sorted value (students who did not start) always come last.
   */
  @Transactional(readOnly = true)
  fun getRoster(
    assessmentId: String,
    filter: SessionRosterFilterRequest,
    pagination: PaginationRequest,
  ): PagedResponse<GetSessionRosterEntryResponse> {
    assessmentSessionReader.assertCallerIsCohortFaculty(assessmentId)

    val sortBy = pagination.sortBy ?: DEFAULT_ROSTER_SORT
    val sortKey = findRosterSortKey(sortBy)
    val assessment = assessmentAccessService.findReadableAssessment(assessmentId)
    val now = clock.instant()

    val allSessions = assessmentSessionRepository.findByAssessmentId(assessmentId)
      .onEach { assessmentSessionLifecycle.showExpiryIfTimeRanOut(it, now) }
    val sessionsOfGroup = allSessions.filter { (filter.group == SessionRosterGroup.FINISHED) == it.state.isFinal }

    val rosterByProfileId = assessment.cohortId
      ?.let { cohortId -> cohortMembershipApi.findRoster(cohortId, sessionsOfGroup.map { it.studentProfileId }) }
      .orEmpty()
      .associateBy { it.profileId }

    val startedEntries = buildStartedEntries(assessmentId, sessionsOfGroup, rosterByProfileId, now)
    val notStartedEntries = if (filter.group == SessionRosterGroup.OPEN) {
      buildNotStartedEntries(rosterByProfileId.values, allSessions)
    } else {
      emptyList()
    }

    val matchingEntries = filterByDisplayName(startedEntries + notStartedEntries, filter.search)

    return sortAndPageRoster(matchingEntries, sortBy, sortKey, pagination)
  }

  private fun findRosterSortKey(sortBy: String): RosterSortKey = ROSTER_SORT_KEYS[sortBy]
    ?: throw BadRequestException("Não é possível ordenar por '$sortBy'. Campos permitidos: ${ROSTER_SORT_KEYS.keys.joinToString(", ")}")

  private fun buildStartedEntries(
    assessmentId: String,
    sessions: List<AssessmentSession>,
    rosterByProfileId: Map<String, CohortRosterEntryView>,
    now: Instant,
  ): List<GetSessionRosterEntryResponse> {
    val reopeningsBySessionId = assessmentSessionEventRepository
      .countByTypePerSessionOfAssessment(assessmentId, AssessmentSessionEventType.REOPENED)
      .associate { it.sessionId to it.total.toInt() }
    val canViewScoring = assessmentSessionReader.studentScoringVisibility(assessmentId)

    return sessions.map { session ->
      val rosterEntry = rosterByProfileId[session.studentProfileId]

      GetSessionRosterEntryResponse(
        studentProfileId = session.studentProfileId,
        displayName = rosterEntry?.displayName,
        currentMember = rosterEntry?.current ?: false,
        attempt = 1 + (reopeningsBySessionId[session.id] ?: 0),
        elapsedSeconds = Duration.between(session.startedAt, session.finishedAt ?: now).seconds.coerceAtLeast(0),
        session = GetAssessmentSessionResponse.fromSession(session, now, canViewScoring(session.studentProfileId)),
      )
    }
  }

  /** Current students of the cohort without any session, in any group. */
  private fun buildNotStartedEntries(
    roster: Collection<CohortRosterEntryView>,
    allSessions: List<AssessmentSession>,
  ): List<GetSessionRosterEntryResponse> {
    val startedProfileIds = allSessions.map { it.studentProfileId }.toSet()

    return roster
      .filter { it.current && it.role == STUDENT_ROLE && it.profileId !in startedProfileIds }
      .map { GetSessionRosterEntryResponse(it.profileId, it.displayName, true, 0, null, null) }
  }

  private fun filterByDisplayName(entries: List<GetSessionRosterEntryResponse>, search: String?): List<GetSessionRosterEntryResponse> {
    val term = search?.trim()?.takeIf(String::isNotEmpty)?.let(::foldForSearch) ?: return entries

    return entries.filter { foldForSearch(it.displayName.orEmpty()).contains(term) }
  }

  private fun sortAndPageRoster(
    entries: List<GetSessionRosterEntryResponse>,
    sortBy: String,
    sortKey: RosterSortKey,
    pagination: PaginationRequest,
  ): PagedResponse<GetSessionRosterEntryResponse> {
    val descending = pagination.sortDirection.equals("desc", ignoreCase = true)
    val byName = compareBy<GetSessionRosterEntryResponse> { foldForSearch(it.displayName.orEmpty()) }
    val sorted = entries.sortedWith(compareByKeyWithEmptyLast(sortKey, descending).then(byName))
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

  /** Only the present values follow the direction: entries without a value stay at the end either way. */
  private fun compareByKeyWithEmptyLast(sortKey: RosterSortKey, descending: Boolean) = Comparator<GetSessionRosterEntryResponse> { first, second ->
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

  companion object {
    private const val STUDENT_ROLE = "STUDENT"
    private const val DEFAULT_ROSTER_SORT = "startedAt"

    private val ROSTER_SORT_KEYS: Map<String, RosterSortKey> = mapOf(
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
  }
}

/** Value of a roster entry used to sort the roster; null when the entry has no value. */
private typealias RosterSortKey = (GetSessionRosterEntryResponse) -> Comparable<*>?