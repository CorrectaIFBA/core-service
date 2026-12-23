package io.correcta.workspace.models.request

import io.correcta.evaluation.api.messaging.EvaluationPart
import io.correcta.evaluation.api.messaging.EvaluationType
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.workspace.entities.AssessmentQuestionSubmission
import io.correcta.workspace.entities.AssessmentQuestionWorkspace

/**
 * Official evaluation of a submission; the result is tied to [submission]. [reevaluatedParts] runs those parts of it
 * again, the test cases limited to [reevaluatedTestCaseIds] when given.
 */
data class FinalEvaluationRequest(
  val submission: AssessmentQuestionSubmission,
  val workspace: AssessmentQuestionWorkspace,
  val reevaluatedParts: Set<EvaluationPart>? = null,
  val reevaluatedTestCaseIds: Set<String>? = null,
) : EvaluationRequest {

  override fun toPayload() = TriggerEvaluationRequest(
    type = EvaluationType.FINAL,

    sourceCode = submission.draftRevision.sourceCode,
    language = submission.draftRevision.language,

    revision = submission.draftRevision.revision.toLong(),
    submissionId = submission.id,
    workspaceId = workspace.id!!,
    assessmentId = workspace.assessmentId,
    questionId = workspace.questionId,
    studentProfileId = workspace.studentProfileId,
    reevaluatedParts = reevaluatedParts,
    reevaluatedTestCaseIds = reevaluatedTestCaseIds,
  )
}