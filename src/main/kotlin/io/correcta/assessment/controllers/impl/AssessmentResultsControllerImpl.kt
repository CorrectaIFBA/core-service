package io.correcta.assessment.controllers.impl

import io.correcta.assessment.controllers.AssessmentResultsController
import io.correcta.assessment.models.response.GetAssessmentQuestionResultResponse
import io.correcta.assessment.service.AssessmentQuestionResultService
import org.springframework.web.bind.annotation.RestController

/** Delegates [AssessmentResultsController] to [AssessmentQuestionResultService]. */
@RestController
class AssessmentResultsControllerImpl(
  val assessmentQuestionResultService: AssessmentQuestionResultService,
) : AssessmentResultsController {

  override fun getAssessmentResults(assessmentId: String): List<GetAssessmentQuestionResultResponse> = assessmentQuestionResultService.getAssessmentResults(assessmentId)
}