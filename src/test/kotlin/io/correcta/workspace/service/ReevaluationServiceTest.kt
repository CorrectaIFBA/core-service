package io.correcta.workspace.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.evaluation.api.messaging.EvaluationPart
import io.correcta.workspace.models.request.FinalEvaluationRequest
import io.correcta.workspace.repositories.AssessmentQuestionSubmissionRepository
import io.correcta.workspace.repositories.AssessmentQuestionWorkspaceRepository
import io.correcta.workspace.service.Fixtures.ASSESSMENT_ID
import io.correcta.workspace.service.Fixtures.QUESTION_ID
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import java.util.Optional
import kotlin.test.assertEquals

class ReevaluationServiceTest {

  private val assessmentApi = mock(AssessmentApi::class.java)
  private val workspaceRepository = mock(AssessmentQuestionWorkspaceRepository::class.java)
  private val submissionRepository = mock(AssessmentQuestionSubmissionRepository::class.java)
  private val evaluationService = mock(WorkspaceEvaluationService::class.java)
  private val service = ReevaluationService(assessmentApi, mock(CohortMembershipApi::class.java), workspaceRepository, submissionRepository, evaluationService)

  private val submitted = Fixtures.workspace("w1", revision = 1)
  private val submission = Fixtures.submission(submitted, Fixtures.draft(submitted, 1))

  @BeforeEach
  fun setUp() {
    `when`(workspaceRepository.findByAssessmentIdAndQuestionId(ASSESSMENT_ID, QUESTION_ID)).thenReturn(listOf(submitted, Fixtures.workspace("w2")))
    `when`(submissionRepository.findFirstByWorkspaceIdOrderBySubmissionNumberDesc("w1")).thenReturn(Optional.of(submission))
    `when`(submissionRepository.findFirstByWorkspaceIdOrderBySubmissionNumberDesc("w2")).thenReturn(Optional.empty())
  }

  @Test
  fun `edited test cases run again on the latest submissions, and the grades stay`() {
    service.reevaluateQuestion(ASSESSMENT_ID, QUESTION_ID, setOf("t1"), criteriaEdited = false)

    val request = FinalEvaluationRequest(submission, submitted, setOf(EvaluationPart.TEST_CASES), setOf("t1"))
    verify(evaluationService).triggerEvaluationOrchestrator(request)
    verifyNoMoreInteractions(evaluationService)
    verifyNoInteractions(assessmentApi)
    assertEquals(setOf("t1"), request.toPayload().reevaluatedTestCaseIds)
  }

  @Test
  fun `edited criteria run only the LLM evaluation again`() {
    service.reevaluateQuestion(ASSESSMENT_ID, QUESTION_ID, emptySet(), criteriaEdited = true)

    verify(evaluationService).triggerEvaluationOrchestrator(
      FinalEvaluationRequest(submission, submitted, setOf(EvaluationPart.CRITERIA), emptySet()),
    )
  }
}