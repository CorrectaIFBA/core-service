package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentSessionState
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.assessment.support.Fixtures.assessment
import io.correcta.assessment.support.Fixtures.session
import io.correcta.assessment.support.mock
import io.correcta.assessment.support.whenever
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.verify

class SupportServicesTest {

  @Test
  fun `the sweeper refreshes every running session, even after a failure`() {
    val repository = mock<AssessmentSessionRepository>()
    val sessionService = mock<AssessmentSessionService>()
    val sweeper = AssessmentSessionSweeper(repository, sessionService)
    val assessment = assessment()
    whenever(repository.findByState(AssessmentSessionState.IN_PROGRESS))
      .thenReturn(listOf(session(assessment, id = "session-1"), session(assessment, id = "session-2")))
    doThrow(IllegalStateException("boom")).`when`(sessionService).expireSessionIfTimeRanOut("session-1")

    sweeper.expireTimedOutSessions()

    verify(sessionService).expireSessionIfTimeRanOut("session-2")
    assertSame(repository, sweeper.assessmentSessionRepository)
    assertSame(sessionService, sweeper.assessmentSessionService)
  }
}