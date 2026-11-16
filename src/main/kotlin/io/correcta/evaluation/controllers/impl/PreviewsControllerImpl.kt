package io.correcta.evaluation.controllers.impl

import io.correcta.core.security.ScopeEvaluatorComponent
import io.correcta.evaluation.controllers.PreviewsController
import io.correcta.evaluation.service.PreviewCancelService
import org.springframework.web.bind.annotation.RestController

@RestController
class PreviewsControllerImpl(
  val previewCancelService: PreviewCancelService,
  val scopeEvaluator: ScopeEvaluatorComponent,
) : PreviewsController {

  override fun cancelPreview(executionId: String) {
    previewCancelService.cancel(executionId, scopeEvaluator.currentProfile()!!.profileId)
  }
}