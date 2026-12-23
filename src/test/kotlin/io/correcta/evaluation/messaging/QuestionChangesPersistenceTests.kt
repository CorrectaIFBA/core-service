package io.correcta.evaluation.messaging

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentQuestionView
import io.correcta.assessment.api.AssessmentTestcaseView
import io.correcta.evaluation.api.messaging.EvaluationPart
import io.correcta.evaluation.api.messaging.EvaluationType
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.entities.CriterionEvidence
import io.correcta.evaluation.entities.CriterionEvidenceType
import io.correcta.evaluation.entities.CriterionResult
import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.entities.TestCaseResult
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.messaging.questions.QuestionItemsDeletedListener
import io.correcta.evaluation.models.enums.TestcaseType
import io.correcta.evaluation.repositories.EvaluationRepository
import io.correcta.evaluation.service.FinalEvaluationService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.springframework.amqp.core.Message
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.assertEquals

/** Deleting and running again single results against a real schema, where their unique index and foreign keys apply. */
@ActiveProfiles("test")
@SpringBootTest
class QuestionChangesPersistenceTests(
  @Autowired val listener: QuestionItemsDeletedListener,
  @Autowired val service: FinalEvaluationService,
  @Autowired val repository: EvaluationRepository,
  @Autowired val transactionTemplate: TransactionTemplate,
) {

  @MockitoBean
  lateinit var assessmentApi: AssessmentApi

  private val submissionId = UUID.randomUUID().toString()
  private val questionId = UUID.randomUUID().toString()

  @BeforeEach
  fun saveEvaluation() {
    val evaluation = Evaluation(
      submissionId = submissionId,
      workspaceId = "w1",
      assessmentId = "a1",
      questionId = questionId,
      studentProfileId = "s1",
      revision = 1,
      status = EvaluationStatus.COMPLETED,
      testCaseEvaluationStatus = EvaluationStatus.COMPLETED,
      criteriaEvaluationStatus = EvaluationStatus.COMPLETED,
    )

    listOf("t1", "t2").forEachIndexed { index, id ->
      TestCaseResult(evaluation = evaluation, testCaseId = id, position = index, type = TestcaseType.PUBLIC, status = TestCaseResultStatus.PASSED)
    }

    val criterion = CriterionResult(evaluation = evaluation, criterionId = "c1", title = "t", description = "d", weight = 1.0)
    CriterionEvidence(criterionResult = criterion, ordinal = 0, type = CriterionEvidenceType.INFO, impact = BigDecimal.ZERO, comment = "x", positions = mutableListOf())

    repository.saveAndFlush(evaluation)
  }

  private fun <T : Any> stored(read: (Evaluation) -> T): T = transactionTemplate.execute { read(repository.findBySubmissionId(submissionId)!!) }!!

  @Test
  fun `deletes the results of a deleted test case and of a deleted criterion`() {
    listener.onQuestionItemsDeleted(
      Message("""{"assessmentId":"a1","questionId":"$questionId","testcaseIds":["t2"],"criterionIds":["c1"]}""".toByteArray()),
    )

    assertEquals(listOf("t1"), stored { evaluation -> evaluation.testCaseResults.map { it.testCaseId } })
    assertEquals(0, stored { it.criterionResults.size })
    assertEquals(EvaluationStatus.SKIPPED, stored { it.criteriaEvaluationStatus })
    assertEquals(EvaluationStatus.COMPLETED, stored { it.status })
  }

  @Test
  fun `replaces only the result of the edited test case`() {
    val testcases = listOf("t1", "t2").mapIndexed { index, id -> AssessmentTestcaseView(id, questionId, index, "in", "out", 1, 64, "PUBLIC", "", "") }
    `when`(assessmentApi.getQuestion("a1", questionId, "C", null))
      .thenReturn(AssessmentQuestionView(questionId, "a1", "", "C", "", testcases, emptyList()))

    service.execute(
      TriggerEvaluationRequest(
        type = EvaluationType.FINAL,
        sourceCode = "code",
        language = "C",
        revision = 1,
        submissionId = submissionId,
        workspaceId = "w1",
        assessmentId = "a1",
        questionId = questionId,
        studentProfileId = "s1",
        reevaluatedParts = setOf(EvaluationPart.TEST_CASES),
        reevaluatedTestCaseIds = setOf("t2"),
      ),
    )

    assertEquals(
      mapOf("t1" to TestCaseResultStatus.PASSED, "t2" to TestCaseResultStatus.PENDING),
      stored { evaluation -> evaluation.testCaseResults.associate { it.testCaseId to it.status } },
    )
    assertEquals(1, stored { it.criterionResults.size })
  }
}