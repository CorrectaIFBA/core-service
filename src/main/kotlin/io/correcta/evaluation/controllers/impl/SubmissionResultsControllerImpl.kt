package io.correcta.evaluation.controllers.impl

import io.correcta.core.exceptions.InternalServerErrorException
import io.correcta.core.security.ScopeEvaluatorComponent
import io.correcta.evaluation.controllers.SubmissionResultsController
import io.correcta.evaluation.models.response.GetResultSummaryResponse
import io.correcta.evaluation.models.response.GetSubmissionResultResponse
import io.correcta.evaluation.service.SubmissionResultService
import org.springframework.web.bind.annotation.RestController

@RestController
class SubmissionResultsControllerImpl(
  val submissionResultService: SubmissionResultService,
  val scopeEvaluator: ScopeEvaluatorComponent,
) : SubmissionResultsController {

  override fun getSubmissionResults(assessmentId: String, profileId: String?): List<GetSubmissionResultResponse> {
    val authenticatedProfileId = scopeEvaluator.currentProfile()?.profileId
      ?: throw InternalServerErrorException("Falha ao recuperar o principal da autenticação")

    return submissionResultService.getSubmissionResults(authenticatedProfileId, assessmentId, profileId ?: authenticatedProfileId)
  }

  override fun getResultSummary(assessmentId: String, profileId: String?): GetResultSummaryResponse {
    val authenticatedProfileId = authenticatedProfileId()

    return submissionResultService.getResultSummary(authenticatedProfileId, assessmentId, profileId ?: authenticatedProfileId)
  }

  override fun getStudentResultSummaries(assessmentId: String): List<GetResultSummaryResponse> = submissionResultService.getStudentResultSummaries(authenticatedProfileId(), assessmentId)

  private fun authenticatedProfileId(): String = scopeEvaluator.currentProfile()?.profileId
    ?: throw InternalServerErrorException("Falha ao recuperar o principal da autenticação")
}