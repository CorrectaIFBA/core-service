package io.correcta.assessment.service

import io.correcta.assessment.api.messaging.SessionEndedMessage
import io.correcta.assessment.api.messaging.SessionMessaging
import io.correcta.assessment.entities.AssessmentSession
import io.correcta.assessment.entities.AssessmentSessionEvent
import io.correcta.assessment.entities.AssessmentSessionEventType
import io.correcta.assessment.entities.AssessmentSessionState
import io.correcta.assessment.repositories.AssessmentSessionEventRepository
import io.correcta.core.outbox.Outbox
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Instant

/**
 * State changes shared by every operation on a session: expiry, finish and the event log.
 *
 * A running session expires when the clock passes [AssessmentSession.expiresAt]. Write paths store the
 * expiry ([expireIfTimeRanOut]); read-only paths only show it in the response ([showExpiryIfTimeRanOut]).
 * Every end of a session except a student delivery sends `session.ended` to the workspace module through the outbox.
 */
@Component
class AssessmentSessionLifecycle(
  val assessmentSessionEventRepository: AssessmentSessionEventRepository,
  val outbox: Outbox,
  val clock: Clock,
) {

  /** Finishes the session as EXPIRED, at its expiry, when its time ran out before [now]. */
  fun expireIfTimeRanOut(session: AssessmentSession, now: Instant) {
    val expiredAt = findPendingExpiry(session, now) ?: return

    finishSession(session, AssessmentSessionState.EXPIRED, expiredAt, AssessmentSessionEventType.EXPIRED)
  }

  /** Shows the session as EXPIRED when its time ran out, without recording the event or sending `session.ended`. */
  fun showExpiryIfTimeRanOut(session: AssessmentSession, now: Instant) {
    val expiredAt = findPendingExpiry(session, now) ?: return

    session.state = AssessmentSessionState.EXPIRED
    session.finishedAt = expiredAt
  }

  /** Expiry of a running session whose time ran out before [now], or null when there is none. */
  fun findPendingExpiry(session: AssessmentSession, now: Instant): Instant? {
    if (session.state.isFinal) return null

    return session.expiresAt?.takeIf { now > it }
  }

  /** Moves the session to the final [state], records [eventType] and, unless it is a delivery, queues `session.ended`. */
  fun finishSession(
    session: AssessmentSession,
    state: AssessmentSessionState,
    finishedAt: Instant,
    eventType: AssessmentSessionEventType,
    actorProfileId: String? = null,
  ) {
    session.state = state
    session.finishedAt = finishedAt

    recordEvent(session, eventType, finishedAt, actorProfileId)

    if (eventType != AssessmentSessionEventType.SUBMITTED) {
      enqueueSessionEnded(session, state, eventType, finishedAt)
    }
  }

  /** Appends an event to the log of the session. */
  fun recordEvent(
    session: AssessmentSession,
    type: AssessmentSessionEventType,
    occurredAt: Instant,
    actorProfileId: String? = null,
    detail: String? = null,
  ) {
    assessmentSessionEventRepository.save(
      AssessmentSessionEvent(
        session = session,
        type = type,
        occurredAt = occurredAt,
        receivedAt = clock.instant(),
        actorProfileId = actorProfileId,
        detail = detail,
      ),
    )
  }

  private fun enqueueSessionEnded(
    session: AssessmentSession,
    state: AssessmentSessionState,
    eventType: AssessmentSessionEventType,
    endedAt: Instant,
  ) {
    outbox.enqueue(
      SessionMessaging.EXCHANGE,
      SessionMessaging.SESSION_ENDED_KEY,
      SessionEndedMessage(
        sessionId = session.id!!,
        assessmentId = session.assessment.id!!,
        studentProfileId = session.studentProfileId,
        state = state.name,
        reason = eventType.name,
        endedAt = endedAt.toString(),
      ),
    )
  }
}