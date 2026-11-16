package io.correcta.evaluation.service

import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationRequest
import io.correcta.core.security.ScopeEvaluatorComponent
import io.correcta.evaluation.api.messaging.EvaluationType
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.messaging.events.models.EvaluationEvent
import io.correcta.evaluation.models.response.GetEvaluationResponse
import io.correcta.evaluation.repositories.EvaluationRepository
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class EvaluationService(
  val evaluationRepository: EvaluationRepository,
  val previewEvaluationService: PreviewEvaluationService,
  val finalEvaluationService: FinalEvaluationService,
  val scopeEvaluator: ScopeEvaluatorComponent,
) {

  @Transactional(readOnly = true)
  fun getEvaluations(pagination: PaginationRequest): PagedResponse<GetEvaluationResponse> {
    TODO("Not implemented")
  }

  @Cacheable(cacheNames = [EVALUATIONS_CACHE], key = "#evaluationId")
  @Transactional(readOnly = true)
  fun getEvaluation(evaluationId: String): GetEvaluationResponse {
    TODO("Not implemented")
  }

  @Transactional
  fun evaluate(request: TriggerEvaluationRequest) {
    when (request.type) {
      EvaluationType.PARTIAL -> previewEvaluationService.execute(request)
      EvaluationType.FINAL -> finalEvaluationService.execute(request)
    }
  }

  fun onEvaluationEvent(event: EvaluationEvent) {
    when (event.dispatchingType) {
      EvaluationType.PARTIAL -> previewEvaluationService.applyEvent(event)
      EvaluationType.FINAL -> finalEvaluationService.applyEvent(event)
    }
  }

  @Transactional
  fun createEvaluation(): GetEvaluationResponse {
    TODO("Not implemented")
  }

  companion object {
    const val EVALUATIONS_CACHE = "evaluations"
  }
}