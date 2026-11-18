package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentSession
import io.correcta.assessment.models.response.GetAssessmentSessionResponse
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultRepository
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
  val assessmentQuestionRepository: AssessmentQuestionRepository,
  val assessmentQuestionResultRepository: AssessmentQuestionResultRepository,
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

  /** Maps [session] to a response, with what its student may see of the scoring. */
  fun buildSessionResponse(session: AssessmentSession, now: Instant): GetAssessmentSessionResponse = GetAssessmentSessionResponse.fromSession(
    session,
    now,
    studentScoringVisibility(session.assessment.id!!)(session.studentProfileId),
  )

  /**
   * Whether each student of the assessment sees the definitive scoring after submitting: when the assessment shows it
   * (true without parameters) and, when it waits for the grades (`showTestcaseScoringOnlyAfterGrading`), once every
   * question of the student has a score. When it waits for grades the students never see (`showAssignedGrades` off),
   * the scoring stays hidden. Reads the grades once, so lists of sessions can ask per student.
   */
  fun studentScoringVisibility(assessmentId: String): (studentProfileId: String) -> Boolean {
    val parameters = assessmentParametersRepository.findByAssessmentId(assessmentId)

    if (parameters?.canViewDefinitiveTestcaseScoringAfterSubmission == false) return { false }
    if (parameters?.showTestcaseScoringOnlyAfterGrading != true) return { true }
    if (!parameters.showAssignedGrades) return { false }

    val questionCount = assessmentQuestionRepository.countByAssessmentId(assessmentId)
    val gradedCountsByStudentId = assessmentQuestionResultRepository
      .countGradedQuestionsPerStudent(assessmentId)
      .associate { it.studentProfileId to it.gradedCount }

    return { studentProfileId -> (gradedCountsByStudentId[studentProfileId] ?: 0) >= questionCount }
  }
}