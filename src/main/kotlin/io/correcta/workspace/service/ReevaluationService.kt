package io.correcta.workspace.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.core.exceptions.NotFoundException
import io.correcta.evaluation.api.messaging.EvaluationPart
import io.correcta.workspace.models.request.FinalEvaluationRequest
import io.correcta.workspace.models.response.ReevaluateSubmissionResponse
import io.correcta.workspace.repositories.AssessmentQuestionSubmissionRepository
import io.correcta.workspace.repositories.AssessmentQuestionWorkspaceRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Faculty ask for a student's submission to be evaluated again: the latest submission of every question goes back to
 * the evaluation module with the parts to run again, and the student's grades may be cleared with it. The results replace the earlier ones as they come.
 */
@Service
class ReevaluationService(
  val assessmentApi: AssessmentApi,
  val cohortMembershipApi: CohortMembershipApi,
  val assessmentQuestionWorkspaceRepository: AssessmentQuestionWorkspaceRepository,
  val assessmentQuestionSubmissionRepository: AssessmentQuestionSubmissionRepository,
  val workspaceEvaluationService: WorkspaceEvaluationService,
) {

  @Transactional
  fun reevaluate(
    authenticatedProfileId: String,
    assessmentId: String,
    studentProfileId: String,
    parts: Set<EvaluationPart>,
    clearGrades: Boolean,
  ): ReevaluateSubmissionResponse {
    val assessment = assessmentApi.findAssessment(assessmentId)
      ?: throw NotFoundException("Avaliação $assessmentId não encontrada.")

    val membership = assessment.cohortId?.let { cohortMembershipApi.findCurrentMembership(it, authenticatedProfileId) }

    if (membership?.role != "FACULTY") {
      throw NotFoundException("Só os docentes da turma podem reavaliar os envios da avaliação $assessmentId.")
    }

    val submissions = assessmentQuestionWorkspaceRepository.findByStudentProfileIdAndAssessmentId(studentProfileId, assessmentId)
      .mapNotNull { workspace ->
        assessmentQuestionSubmissionRepository.findByWorkspaceIdOrderBySubmissionNumberDesc(workspace.id!!).firstOrNull()?.let { workspace to it }
      }

    if (submissions.isEmpty()) {
      throw NotFoundException("O estudante $studentProfileId não tem envios na avaliação $assessmentId.")
    }

    for ((workspace, submission) in submissions) {
      workspaceEvaluationService.triggerEvaluationOrchestrator(FinalEvaluationRequest(submission, workspace, reevaluatedParts = parts))
    }

    if (clearGrades) assessmentApi.clearStudentGrades(assessmentId, studentProfileId, authenticatedProfileId)

    log.info("Faculty {} asked to re-evaluate {} of {} questions of student {} in {}.", authenticatedProfileId, parts, submissions.size, studentProfileId, assessmentId)

    return ReevaluateSubmissionResponse(questionCount = submissions.size)
  }

  companion object {
    private val log = LoggerFactory.getLogger(ReevaluationService::class.java)
  }
}