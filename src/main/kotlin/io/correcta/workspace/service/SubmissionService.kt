package io.correcta.workspace.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.messaging.SessionDeliveredMessage
import io.correcta.assessment.api.messaging.SessionMessaging
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.core.exceptions.InternalServerErrorException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.outbox.Outbox
import io.correcta.workspace.entities.AssessmentQuestionDraftRevision
import io.correcta.workspace.entities.AssessmentQuestionSubmission
import io.correcta.workspace.entities.AssessmentQuestionSubmissionStatus
import io.correcta.workspace.entities.AssessmentQuestionWorkspace
import io.correcta.workspace.models.request.FinalEvaluationRequest
import io.correcta.workspace.models.response.GetWorkspaceResponse
import io.correcta.workspace.repositories.AssessmentQuestionSubmissionRepository
import io.correcta.workspace.repositories.AssessmentQuestionWorkspaceRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock

/**
 * Turns the latest draft of each workspace into a numbered submission and asks for its final evaluation.
 *
 * Two triggers: the student delivering the whole assessment, and the session ending (handled by
 * [io.correcta.workspace.messaging.session.SessionEndedListener]).
 */
@Service
class SubmissionService(
  val assessmentApi: AssessmentApi,
  val assessmentQuestionSubmissionRepository: AssessmentQuestionSubmissionRepository,
  val assessmentQuestionWorkspaceRepository: AssessmentQuestionWorkspaceRepository,
  val cohortMembershipApi: CohortMembershipApi,
  val workspaceEvaluationService: WorkspaceEvaluationService,
  val workspaceReader: WorkspaceReader,
  val submissionWindowGuard: SubmissionWindowGuard,
  val transactionTemplate: TransactionTemplate,
  val outbox: Outbox,
  val clock: Clock,
) {

  /**
   * Student-initiated delivery. Checks the deadline, submits every workspace and only then queues
   * `session.delivered`, so the session is never closed with an answer left out.
   * Safe to retry: workspaces already submitted are skipped and the message is simply sent again.
   */
  fun submitAllWorkspacesForAssessment(profileId: String, assessmentId: String) {
    submissionWindowGuard.assertAcceptsSubmissions(assessmentId, profileId)

    val deliveredAt = clock.instant()

    submitAllWorkspacesForStudent(assessmentId, profileId)

    transactionTemplate.executeWithoutResult {
      outbox.enqueue(
        SessionMessaging.EXCHANGE,
        SessionMessaging.SESSION_DELIVERED_KEY,
        SessionDeliveredMessage(
          assessmentId = assessmentId,
          studentProfileId = profileId,
          deliveredAt = deliveredAt.toString(),
        ),
      )
    }
  }

  /**
   * Submits the latest draft of every workspace of a student in an assessment, one transaction per workspace.
   * Does NOT check the deadline: system callers (the session-ended listener) act because the session ended.
   * Throws 500 after trying every workspace if any of them failed.
   */
  fun submitAllWorkspacesForStudent(assessmentId: String, studentProfileId: String) {
    val workspaces = assessmentQuestionWorkspaceRepository
      .findByStudentProfileIdAndAssessmentId(studentProfileId, assessmentId)

    var failures = 0

    for (workspace in workspaces) {
      try {
        transactionTemplate.executeWithoutResult { submitLatestDraft(workspace.id!!) }
      } catch (e: Exception) {
        failures++

        log.error("Failed to submit workspace ${workspace.id} of assessment $assessmentId for student $studentProfileId.", e)
      }
    }

    if (failures > 0) {
      throw InternalServerErrorException("Falha ao submeter $failures de ${workspaces.size} questões da avaliação $assessmentId.")
    }
  }

  // students might see their own submitted workspaces, and faculty might see the submitted workspaces of their students. This endpoint is for both.
  @Transactional
  fun getSubmittedWorkspacesForAssessment(authenticatedProfileId: String, assessmentId: String, targetProfileId: String?): List<GetWorkspaceResponse> {
    val assessment = assessmentApi.findAssessment(assessmentId)
      ?: throw NotFoundException("Avaliação $assessmentId não encontrada.")

    val cohortMembership = cohortMembershipApi.findCurrentMembership(assessment.cohortId!!, authenticatedProfileId)
      ?: throw NotFoundException("O usuário autenticado não pertence à turma relacionada à avaliação $assessmentId.")

    val isTheOwnerStudent = authenticatedProfileId == targetProfileId
    val isFacultyOfTheCohort = cohortMembership.role == "FACULTY"

    if (!isTheOwnerStudent && !isFacultyOfTheCohort) {
      throw NotFoundException("O usuário autenticado não tem permissão para acessar os workspaces submetidos do perfil $targetProfileId na avaliação $assessmentId.")
    }

    val profileIdToFetch = targetProfileId ?: authenticatedProfileId

    val workspaces = assessmentQuestionWorkspaceRepository
      .findByStudentProfileIdAndAssessmentId(profileIdToFetch, assessmentId)

    return workspaces.map { workspace ->
      val latestSubmission = assessmentQuestionSubmissionRepository
        .findByWorkspaceIdOrderBySubmissionNumberDesc(workspace.id!!)
        .firstOrNull()

      GetWorkspaceResponse.fromWorkspace(workspace, latestSubmission?.draftRevision)
    }
  }

  /** Submits one workspace at its current revision; workspaces without a draft are skipped. */
  private fun submitLatestDraft(workspaceId: String) {
    val workspace = assessmentQuestionWorkspaceRepository.findById(workspaceId).orElseThrow {
      NotFoundException("Não foi possível encontrar o workspace $workspaceId.")
    }

    val latestDraft = workspaceReader.latestDraft(workspace)

    if (latestDraft == null) {
      log.info("Skipping workspace $workspaceId: no draft to submit.")

      return
    }

    createSubmission(workspace, latestDraft)
  }

  /**
   * Creates the next submission of a workspace and enqueues its FINAL evaluation, in the caller's transaction.
   *
   * The workspace row is locked first so concurrent submits of the same workspace are serialized.
   * If the ACTIVE submission already points at this draft revision nothing happens (idempotent);
   * otherwise the previous ACTIVE submission becomes SUPERSEDED, so at most one is ACTIVE per workspace.
   */
  private fun createSubmission(workspace: AssessmentQuestionWorkspace, draftRevision: AssessmentQuestionDraftRevision) {
    val workspaceId = workspace.id!!

    assessmentQuestionWorkspaceRepository.findByIdForUpdate(workspaceId)

    val pastSubmissions = assessmentQuestionSubmissionRepository.findByWorkspaceIdOrderBySubmissionNumberDesc(workspaceId)
    val latestSubmission = pastSubmissions.firstOrNull()

    if (latestSubmission != null &&
      latestSubmission.status == AssessmentQuestionSubmissionStatus.ACTIVE &&
      latestSubmission.draftRevision.revision == draftRevision.revision
    ) {
      log.info("Workspace $workspaceId already has an ACTIVE submission for draft revision ${draftRevision.revision}. Nothing to do.")

      return
    }

    for (submission in pastSubmissions.filter { it.status == AssessmentQuestionSubmissionStatus.ACTIVE }) {
      submission.status = AssessmentQuestionSubmissionStatus.SUPERSEDED
    }

    assessmentQuestionSubmissionRepository.saveAllAndFlush(pastSubmissions)

    val submission = assessmentQuestionSubmissionRepository.save(
      AssessmentQuestionSubmission(
        workspace = workspace,
        draftRevision = draftRevision,
        submissionNumber = (latestSubmission?.submissionNumber ?: 0) + 1,
      ),
    )

    workspaceEvaluationService.triggerEvaluationOrchestrator(
      request = FinalEvaluationRequest(
        submission = submission,
        workspace = workspace,
      ),
    )

    log.info("Workspace $workspaceId submitted successfully. Submission number: ${submission.submissionNumber}, draft revision: ${draftRevision.revision}")
  }

  companion object {
    private val log = LoggerFactory.getLogger(SubmissionService::class.java)
  }
}