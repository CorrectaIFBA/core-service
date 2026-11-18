package io.correcta.assessment.controllers.impl

import io.correcta.assessment.controllers.AssessmentStudentResultsController
import io.correcta.assessment.models.response.GetAssessmentQuestionResultLogResponse
import io.correcta.assessment.models.response.GetAssessmentQuestionResultResponse
import io.correcta.assessment.service.AssessmentQuestionResultService
import org.springframework.web.bind.annotation.RestController

/** Delegates [AssessmentStudentResultsController] to [AssessmentQuestionResultService]. */
@RestController
class AssessmentStudentResultsControllerImpl(
  val assessmentQuestionResultService: AssessmentQuestionResultService,
) : AssessmentStudentResultsController {

  override fun getStudentResults(assessmentId: String, studentProfileId: String): List<GetAssessmentQuestionResultResponse> = assessmentQuestionResultService.getStudentResults(assessmentId, studentProfileId)

  override fun getStudentResultLogs(assessmentId: String, studentProfileId: String): List<GetAssessmentQuestionResultLogResponse> = assessmentQuestionResultService.getStudentResultLogs(assessmentId, studentProfileId)
}