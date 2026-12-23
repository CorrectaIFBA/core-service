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
 * Evaluates submissions again, when faculty ask for a student's or edit a question. For a student: the latest submission of every question goes back to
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

  /**
   * Evaluates the latest submission of every student in the question again, after faculty edited [testcaseIds] or the
   * criteria. Only the edited test cases run; the LLM rates every criterion. Grades are kept.
   */
  @Transactional
  fun reevaluateQuestion(assessmentId: String, questionId: String, testcaseIds: Set<String>, criteriaEdited: Boolean) {
    val parts = setOfNotNull(
      EvaluationPart.TEST_CASES.takeIf { testcaseIds.isNotEmpty() },
      EvaluationPart.CRITERIA.takeIf { criteriaEdited },
    )

    val submissions = assessmentQuestionWorkspaceRepository.findByAssessmentIdAndQuestionId(assessmentId, questionId)
      .mapNotNull { workspace ->
        assessmentQuestionSubmissionRepository.findFirstByWorkspaceIdOrderBySubmissionNumberDesc(workspace.id!!).orElse(null)?.let { workspace to it }
      }

    for ((workspace, submission) in submissions) {
      workspaceEvaluationService.triggerEvaluationOrchestrator(
        FinalEvaluationRequest(submission, workspace, reevaluatedParts = parts, reevaluatedTestCaseIds = testcaseIds),
      )
    }

    log.info("Question {} of {} was edited: re-evaluating {} of {} submissions.", questionId, assessmentId, parts, submissions.size)
  }

  companion object {
    private val log = LoggerFactory.getLogger(ReevaluationService::class.java)
  }
}