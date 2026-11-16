package io.correcta.evaluation.controllers.impl

import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationRequest
import io.correcta.evaluation.controllers.EvaluationsController
import io.correcta.evaluation.models.response.GetEvaluationResponse
import io.correcta.evaluation.service.EvaluationService
import org.springframework.web.bind.annotation.RestController

@RestController
class EvaluationsControllerImpl(
  val evaluationService: EvaluationService,
) : EvaluationsController {

  override fun getEvaluations(pagination: PaginationRequest): PagedResponse<GetEvaluationResponse> = evaluationService.getEvaluations(pagination)

  override fun getEvaluation(evaluationId: String): GetEvaluationResponse = evaluationService.getEvaluation(evaluationId)

  override fun createEvaluation(): GetEvaluationResponse = evaluationService.createEvaluation()
}