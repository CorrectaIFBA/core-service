package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentSession
import io.correcta.assessment.models.response.GetAssessmentSessionResponse
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.core.exceptions.ForbiddenException
import io.correcta.core.exceptions.NotFoundException
import org.springframework.stereotype.Component
import java.time.Instant

/** Shared read helpers for sessions: loading with access checks and building responses. */
@Component
class AssessmentSessionReader(
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentParametersRepository: AssessmentParametersRepository,
  val assessmentAccessService: AssessmentAccessService,
) {

  /** Locks the session of the caller in the assessment. Throws [NotFoundException] (404) when the caller did not start. */
  fun lockOwnSession(assessmentId: String): AssessmentSession {
    val (_, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    return assessmentSessionRepository.lockByAssessmentIdAndStudentProfileId(assessmentId, membership.profileId)
      ?: throw NotFoundException("Você ainda não iniciou esta atividade.")
  }

  /** Locks a session of the assessment. Throws [NotFoundException] (404) when it does not exist. */
  fun lockSessionOfAssessment(assessmentId: String, sessionId: String): AssessmentSession = assessmentSessionRepository.lockByIdAndAssessmentId(sessionId, assessmentId)
    ?: throw NotFoundException("Sessão não encontrada.")

  /** Loads a session of the assessment. Throws [NotFoundException] (404) when it does not exist. */
  fun findSessionOfAssessment(assessmentId: String, sessionId: String): AssessmentSession = assessmentSessionRepository.findByIdAndAssessmentId(sessionId, assessmentId)
    ?: throw NotFoundException("Sessão não encontrada.")

  /** Throws [ForbiddenException] (403) when the caller is not faculty of the cohort of the assessment. */
  fun assertCallerIsCohortFaculty(assessmentId: String) {
    val (_, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    if (!membership.isFaculty()) {
      throw ForbiddenException("Apenas docentes da turma podem acompanhar as sessões.")
    }
  }

  /** Maps [session] to a response, with the scoring visibility of its assessment. */
  fun buildSessionResponse(session: AssessmentSession, now: Instant): GetAssessmentSessionResponse = GetAssessmentSessionResponse.fromSession(session, now, canStudentsViewScoring(session.assessment.id!!))

  /** Whether students see the definitive scoring after submitting. True when the assessment has no parameters. */
  fun canStudentsViewScoring(assessmentId: String): Boolean = assessmentParametersRepository.findByAssessmentId(assessmentId)
    ?.canViewDefinitiveTestcaseScoringAfterSubmission
    ?: true
}