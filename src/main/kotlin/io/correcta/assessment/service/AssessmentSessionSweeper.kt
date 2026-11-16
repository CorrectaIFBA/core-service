package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentSessionState
import io.correcta.assessment.repositories.AssessmentSessionRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * Scheduled job that stores the expiry of running sessions whose time ran out, so `session.ended` is sent even without requests.
 */
@Component
class AssessmentSessionSweeper(
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentSessionService: AssessmentSessionService,
) {

  /** Expires every running session whose time ran out. A failure in one session does not stop the others. */
  @Scheduled(
    fixedDelayString = "\${sessions.sweep-interval-ms:60000}",
    initialDelayString = "\${sessions.sweep-interval-ms:60000}",
  )
  fun expireTimedOutSessions() {
    val runningSessions = assessmentSessionRepository.findByState(AssessmentSessionState.IN_PROGRESS)

    for (session in runningSessions) {
      try {
        assessmentSessionService.expireSessionIfTimeRanOut(session.id!!)
      } catch (exception: RuntimeException) {
        log.error("Failed to expire session {}", session.id, exception)
      }
    }
  }

  companion object {
    private val log = LoggerFactory.getLogger(AssessmentSessionSweeper::class.java)
  }
}