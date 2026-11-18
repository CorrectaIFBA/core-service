package io.correcta.assessment.controllers.impl

import io.correcta.assessment.controllers.AssessmentQuestionResultsController
import io.correcta.assessment.models.request.GradeAssessmentQuestionResultRequest
import io.correcta.assessment.models.response.GetAssessmentQuestionResultLogResponse
import io.correcta.assessment.models.response.GetAssessmentQuestionResultResponse
import io.correcta.assessment.service.AssessmentQuestionResultService
import org.springframework.web.bind.annotation.RestController

/** Delegates [AssessmentQuestionResultsController] to [AssessmentQuestionResultService]. */
@RestController
class AssessmentQuestionResultsControllerImpl(
  val assessmentQuestionResultService: AssessmentQuestionResultService,
) : AssessmentQuestionResultsController {

  override fun getResults(assessmentId: String, questionId: String): List<GetAssessmentQuestionResultResponse> = assessmentQuestionResultService.getResults(assessmentId, questionId)

  override fun getResult(
    assessmentId: String,
    questionId: String,
    studentProfileId: String,
  ): GetAssessmentQuestionResultResponse = assessmentQuestionResultService.getResult(assessmentId, questionId, studentProfileId)

  override fun gradeResult(
    assessmentId: String,
    questionId: String,
    studentProfileId: String,
    body: GradeAssessmentQuestionResultRequest,
  ): GetAssessmentQuestionResultResponse = assessmentQuestionResultService.gradeResult(assessmentId, questionId, studentProfileId, body)

  override fun getResultLogs(
    assessmentId: String,
    questionId: String,
    studentProfileId: String,
  ): List<GetAssessmentQuestionResultLogResponse> = assessmentQuestionResultService.getResultLogs(assessmentId, questionId, studentProfileId)
}