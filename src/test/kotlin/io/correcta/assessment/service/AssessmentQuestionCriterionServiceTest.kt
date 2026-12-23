package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentQuestionCriterion
import io.correcta.assessment.models.request.BulkUpdateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.request.UpdateAssessmentQuestionCriterionRequest
import io.correcta.assessment.repositories.AssessmentQuestionCriterionRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.support.Fixtures.NOW
import io.correcta.assessment.support.Fixtures.assessment
import io.correcta.assessment.support.Fixtures.question
import io.correcta.assessment.support.anyValue
import io.correcta.assessment.support.mock
import io.correcta.assessment.support.thenReturnFirstArgument
import io.correcta.assessment.support.whenever
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions

/** What each change to the criteria announces to the other modules. */
class AssessmentQuestionCriterionServiceTest {

  private val criterionRepository = mock<AssessmentQuestionCriterionRepository>()
  private val questionRepository = mock<AssessmentQuestionRepository>()
  private val announcer = mock<QuestionChangeAnnouncer>()
  private val service = AssessmentQuestionCriterionService(
    criterionRepository,
    mock(),
    AssessmentQuestionReader(questionRepository, mock(), criterionRepository),
    announcer,
  )

  private val assessment = assessment()
  private val question = question(assessment)
  private val assessmentId = assessment.id!!
  private val questionId = question.id!!
  private val criterion = AssessmentQuestionCriterion(
    id = "c1",
    question = question,
    title = "Recursão",
    description = "Usa recursão",
    weight = 1.0,
    createdAt = NOW,
    updatedAt = NOW,
  )

  @BeforeEach
  fun setUp() {
    whenever(questionRepository.findByIdAndAssessmentId(questionId, assessmentId)).thenReturn(question)
    whenever(criterionRepository.findByIdAndQuestionId("c1", questionId)).thenReturn(criterion)
    whenever(criterionRepository.findByQuestionIdAndIdInOrderByCreatedAtAsc(questionId, listOf("c1"))).thenReturn(listOf(criterion))
    whenever(criterionRepository.save(anyValue<AssessmentQuestionCriterion>())).thenReturnFirstArgument { }
    whenever(criterionRepository.saveAll(anyValue<List<AssessmentQuestionCriterion>>())).thenReturnFirstArgument { }
  }

  @Test
  fun `an edit is announced, and saving the same values is not`() {
    service.updateCriterion(assessmentId, questionId, "c1", UpdateAssessmentQuestionCriterionRequest("Recursão ", "Usa recursão", 1.0))
    verifyNoInteractions(announcer)

    service.updateCriterion(assessmentId, questionId, "c1", UpdateAssessmentQuestionCriterionRequest("Recursão", "Não usa laços", 1.0))
    verify(announcer).criteriaEdited(assessmentId, questionId)
  }

  @Test
  fun `a new weight is announced, and the same weight is not`() {
    fun weigh(weight: Double) = service.bulkUpdateCriteria(
      assessmentId,
      questionId,
      BulkUpdateAssessmentQuestionCriterionRequest(listOf(BulkUpdateAssessmentQuestionCriterionRequest.CriterionWeight("c1", weight))),
    )

    weigh(1.0)
    verifyNoInteractions(announcer)

    weigh(3.0)
    verify(announcer).criteriaEdited(assessmentId, questionId)
  }

  @Test
  fun `deletions are announced`() {
    service.deleteCriterion(assessmentId, questionId, "c1")
    service.bulkDeleteCriteria(assessmentId, questionId, listOf("c1"))

    verify(announcer, times(2)).criteriaDeleted(assessmentId, questionId, listOf("c1"))
  }
}