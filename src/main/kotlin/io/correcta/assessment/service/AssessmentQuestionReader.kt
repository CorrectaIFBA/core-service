package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentQuestion
import io.correcta.assessment.entities.AssessmentQuestionCriterion
import io.correcta.assessment.entities.AssessmentQuestionTestcase
import io.correcta.assessment.repositories.AssessmentQuestionCriterionRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionTestcaseRepository
import io.correcta.core.exceptions.NotFoundException
import org.springframework.stereotype.Component

/** Shared read helpers for questions and their test cases. No access checks: callers check access first. */
@Component
class AssessmentQuestionReader(
  val assessmentQuestionRepository: AssessmentQuestionRepository,
  val assessmentQuestionTestcaseRepository: AssessmentQuestionTestcaseRepository,
  val assessmentQuestionCriterionRepository: AssessmentQuestionCriterionRepository,
) {

  /** Loads a question of the assessment. Throws [NotFoundException] (404) when it does not exist. */
  fun getQuestionOfAssessment(assessmentId: String, questionId: String): AssessmentQuestion = assessmentQuestionRepository.findByIdAndAssessmentId(questionId, assessmentId)
    ?: throw NotFoundException("Questão não encontrada.")

  /** Loads a test case of the question. Throws [NotFoundException] (404) when it does not exist. */
  fun getTestcaseOfQuestion(questionId: String, testcaseId: String): AssessmentQuestionTestcase = assessmentQuestionTestcaseRepository.findByIdAndQuestionId(testcaseId, questionId)
    ?: throw NotFoundException("Caso de teste não encontrado.")

  /** Loads every listed test case of the question. Throws [NotFoundException] (404) when any of them does not exist. */
  fun getTestcasesOfQuestion(questionId: String, testcaseIds: List<String>): List<AssessmentQuestionTestcase> {
    val testcases = assessmentQuestionTestcaseRepository.findByQuestionIdAndIdInOrderByPositionAsc(questionId, testcaseIds)

    if (testcases.size != testcaseIds.toSet().size) {
      throw NotFoundException("Caso de teste não encontrado.")
    }

    return testcases
  }

  /** Loads a criterion of the question. Throws [NotFoundException] (404) when it does not exist. */
  fun getCriterionOfQuestion(questionId: String, criterionId: String): AssessmentQuestionCriterion = assessmentQuestionCriterionRepository.findByIdAndQuestionId(criterionId, questionId)
    ?: throw NotFoundException("Critério não encontrado.")

  /** Loads every listed criterion of the question. Throws [NotFoundException] (404) when any of them does not exist. */
  fun getCriteriaOfQuestion(questionId: String, criterionIds: List<String>): List<AssessmentQuestionCriterion> {
    val criteria = assessmentQuestionCriterionRepository.findByQuestionIdAndIdInOrderByCreatedAtAsc(questionId, criterionIds)

    if (criteria.size != criterionIds.toSet().size) {
      throw NotFoundException("Critério não encontrado.")
    }

    return criteria
  }
}