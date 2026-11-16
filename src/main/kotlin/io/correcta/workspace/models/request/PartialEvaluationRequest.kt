package io.correcta.workspace.models.request

import io.correcta.evaluation.api.messaging.EvaluationType
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.workspace.entities.AssessmentQuestionDraftRevision
import io.correcta.workspace.entities.AssessmentQuestionWorkspace

/** Ad-hoc run of a draft; not tied to any submission. */
data class PartialEvaluationRequest(
  val draftRevision: AssessmentQuestionDraftRevision,
  val workspace: AssessmentQuestionWorkspace,
) : EvaluationRequest {

  override fun toPayload() = TriggerEvaluationRequest(
    type = EvaluationType.PARTIAL,

    sourceCode = draftRevision.sourceCode,
    language = draftRevision.language,

    revision = draftRevision.revision.toLong(),
    submissionId = null,
    workspaceId = workspace.id!!,
    assessmentId = workspace.assessmentId,
    questionId = workspace.questionId,
    studentProfileId = workspace.studentProfileId,
  )
}