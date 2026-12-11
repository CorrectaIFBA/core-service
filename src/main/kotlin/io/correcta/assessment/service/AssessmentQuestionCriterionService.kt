package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentQuestionCriterion
import io.correcta.assessment.models.request.BulkUpdateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.request.CreateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.request.UpdateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.response.GetAssessmentQuestionCriterionResponse
import io.correcta.assessment.repositories.AssessmentQuestionCriterionRepository
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ForbiddenException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Business rules of the criteria of a question. */
@Service
class AssessmentQuestionCriterionService(
  val assessmentQuestionCriterionRepository: AssessmentQuestionCriterionRepository,
  val assessmentAccessService: AssessmentAccessService,
  val assessmentQuestionReader: AssessmentQuestionReader,
) {

  /** Lists the criteria of the question, ordered by creation date. Faculty only: students get [ForbiddenException] (403). */
  @Transactional(readOnly = true)
  fun getCriteria(assessmentId: String, questionId: String): List<GetAssessmentQuestionCriterionResponse> {
    val (_, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    if (!membership.isFaculty()) {
      throw ForbiddenException("Apenas docentes da turma podem ver os critérios.")
    }

    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    return assessmentQuestionCriterionRepository
      .findByQuestionIdOrderByCreatedAtAsc(questionId)
      .map { GetAssessmentQuestionCriterionResponse.fromCriterion(it) }
  }

  /** Creates a criterion. */
  @Transactional
  fun createCriterion(
    assessmentId: String,
    questionId: String,
    request: CreateAssessmentQuestionCriterionRequest,
  ): GetAssessmentQuestionCriterionResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)

    val question = assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    val criterion = assessmentQuestionCriterionRepository.save(
      AssessmentQuestionCriterion(
        question = question,
        title = request.title.trim(),
        description = request.description,
        weight = request.weight!!,
      ),
    )

    return GetAssessmentQuestionCriterionResponse.fromCriterion(criterion)
  }

  /** Replaces the fields of a criterion. */
  @Transactional
  fun updateCriterion(
    assessmentId: String,
    questionId: String,
    criterionId: String,
    request: UpdateAssessmentQuestionCriterionRequest,
  ): GetAssessmentQuestionCriterionResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    val criterion = assessmentQuestionReader.getCriterionOfQuestion(questionId, criterionId)

    criterion.title = request.title.trim()
    criterion.description = request.description
    criterion.weight = request.weight!!

    val updatedCriterion = assessmentQuestionCriterionRepository.save(criterion)

    return GetAssessmentQuestionCriterionResponse.fromCriterion(updatedCriterion)
  }

  /** Sets the weight of each listed criterion to its own value. Throws [BadRequestException] (400) on repeated IDs. */
  @Transactional
  fun bulkUpdateCriteria(
    assessmentId: String,
    questionId: String,
    request: BulkUpdateAssessmentQuestionCriterionRequest,
  ): List<GetAssessmentQuestionCriterionResponse> {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    val weightsById = request.criteria.associate { it.id to it.weight!! }

    if (weightsById.size != request.criteria.size) {
      throw BadRequestException("Cada critério deve aparecer apenas uma vez.")
    }

    val criteria = assessmentQuestionReader.getCriteriaOfQuestion(questionId, weightsById.keys.toList())

    criteria.forEach { it.weight = weightsById.getValue(it.id!!) }

    return assessmentQuestionCriterionRepository
      .saveAll(criteria)
      .map { GetAssessmentQuestionCriterionResponse.fromCriterion(it) }
  }

  /** Deletes a criterion. */
  @Transactional
  fun deleteCriterion(assessmentId: String, questionId: String, criterionId: String) {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    val criterion = assessmentQuestionReader.getCriterionOfQuestion(questionId, criterionId)

    assessmentQuestionCriterionRepository.delete(criterion)
  }

  /** Deletes the listed criteria. Throws [BadRequestException] (400) when the list is empty. */
  @Transactional
  fun bulkDeleteCriteria(assessmentId: String, questionId: String, criterionIds: List<String>) {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    if (criterionIds.isEmpty()) {
      throw BadRequestException("Selecione ao menos um critério.")
    }

    val criteria = assessmentQuestionReader.getCriteriaOfQuestion(questionId, criterionIds)

    assessmentQuestionCriterionRepository.deleteAll(criteria)
  }
}