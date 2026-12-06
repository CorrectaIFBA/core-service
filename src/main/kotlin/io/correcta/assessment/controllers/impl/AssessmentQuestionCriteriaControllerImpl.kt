package io.correcta.assessment.controllers.impl

import io.correcta.assessment.controllers.AssessmentQuestionCriteriaController
import io.correcta.assessment.models.request.BulkUpdateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.request.CreateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.request.UpdateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.response.GetAssessmentQuestionCriterionResponse
import io.correcta.assessment.service.AssessmentQuestionCriterionService
import org.springframework.web.bind.annotation.RestController

/** Delegates [AssessmentQuestionCriteriaController] to [AssessmentQuestionCriterionService]. */
@RestController
class AssessmentQuestionCriteriaControllerImpl(
  val assessmentQuestionCriterionService: AssessmentQuestionCriterionService,
) : AssessmentQuestionCriteriaController {

  override fun getCriteria(assessmentId: String, questionId: String): List<GetAssessmentQuestionCriterionResponse> = assessmentQuestionCriterionService.getCriteria(assessmentId, questionId)

  override fun createCriterion(
    assessmentId: String,
    questionId: String,
    body: CreateAssessmentQuestionCriterionRequest,
  ): GetAssessmentQuestionCriterionResponse = assessmentQuestionCriterionService.createCriterion(assessmentId, questionId, body)

  override fun editCriterion(
    assessmentId: String,
    questionId: String,
    criterionId: String,
    body: UpdateAssessmentQuestionCriterionRequest,
  ): GetAssessmentQuestionCriterionResponse = assessmentQuestionCriterionService.updateCriterion(assessmentId, questionId, criterionId, body)

  override fun bulkEditCriteria(
    assessmentId: String,
    questionId: String,
    body: BulkUpdateAssessmentQuestionCriterionRequest,
  ): List<GetAssessmentQuestionCriterionResponse> = assessmentQuestionCriterionService.bulkUpdateCriteria(assessmentId, questionId, body)

  override fun deleteCriterion(assessmentId: String, questionId: String, criterionId: String) {
    assessmentQuestionCriterionService.deleteCriterion(assessmentId, questionId, criterionId)
  }

  override fun bulkDeleteCriteria(assessmentId: String, questionId: String, body: List<String>) {
    assessmentQuestionCriterionService.bulkDeleteCriteria(assessmentId, questionId, body)
  }
}