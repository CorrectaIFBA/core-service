package io.correcta.evaluation.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentQuestionSummaryView
import io.correcta.assessment.api.AssessmentView
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.core.exceptions.NotFoundException
import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.entities.TestCaseResult
import io.correcta.evaluation.entities.TestCaseResultStatus
import io.correcta.evaluation.models.enums.TestcaseType
import io.correcta.evaluation.models.response.ResultSummaryStatus
import io.correcta.evaluation.repositories.EvaluationRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SubmissionResultServiceTests {

  private val assessmentApi = mock(AssessmentApi::class.java)
  private val cohortMembershipApi = mock(CohortMembershipApi::class.java)
  private val repository = mock(EvaluationRepository::class.java)
  private val service = SubmissionResultService(assessmentApi, cohortMembershipApi, repository)

  private val now = Instant.parse("2026-11-16T10:00:00Z")

  @BeforeEach
  fun setUp() {
    `when`(assessmentApi.findAssessment("a1")).thenReturn(AssessmentView("a1", "c1", "owner", "PUBLISHED"))
    `when`(assessmentApi.findQuestions("a1")).thenReturn(
      listOf(AssessmentQuestionSummaryView("q1", 1, "Soma"), AssessmentQuestionSummaryView("q2", 2, "Média")),
    )
    `when`(cohortMembershipApi.findCurrentMembership("c1", "s1")).thenReturn(CohortMembershipView("c1", "ACTIVE", "s1", "STUDENT"))
    `when`(cohortMembershipApi.findCurrentMembership("c1", "f1")).thenReturn(CohortMembershipView("c1", "ACTIVE", "f1", "FACULTY"))
  }

  /** An evaluation of [questionId] whose test cases passed according to [passed]. */
  private fun evaluation(
    questionId: String,
    vararg passed: Boolean,
    status: EvaluationStatus = EvaluationStatus.COMPLETED,
    revision: Long = 1,
    studentProfileId: String = "s1",
  ) = Evaluation(
    id = "e-$questionId-$revision-$studentProfileId",
    submissionId = "sub-$questionId-$revision",
    workspaceId = "w-$questionId",
    assessmentId = "a1",
    questionId = questionId,
    studentProfileId = studentProfileId,
    revision = revision,
    status = status,
    testCaseEvaluationStatus = status,
    criteriaEvaluationStatus = EvaluationStatus.SKIPPED,
    createdAt = now,
    updatedAt = now,
  ).also { evaluation ->
    passed.forEachIndexed { index, ok ->
      TestCaseResult(
        evaluation = evaluation,
        testCaseId = "t$index",
        position = index,
        type = TestcaseType.PUBLIC,
        status = if (ok) TestCaseResultStatus.PASSED else TestCaseResultStatus.WRONG_ANSWER,
      )
    }
  }

  @Test
  fun `the summary is the mean of every question, a question without evaluation counting as 0`() {
    `when`(repository.findByAssessmentIdAndStudentProfileId("a1", "s1")).thenReturn(listOf(evaluation("q1", true, true, false, false)))

    val summary = service.getResultSummary("s1", "a1", "s1")

    assertEquals(ResultSummaryStatus.READY, summary.status)
    assertEquals(25.0, summary.percentage)
    assertNull(summary.questions, "students do not see each question")
  }

  @Test
  fun `the latest revision of each question counts`() {
    `when`(repository.findByAssessmentIdAndStudentProfileId("a1", "s1")).thenReturn(
      listOf(evaluation("q1", false, revision = 1), evaluation("q1", true, revision = 2), evaluation("q2", true, false)),
    )

    assertEquals(75.0, service.getResultSummary("s1", "a1", "s1").percentage)
  }

  @Test
  fun `a running evaluation keeps the summary pending, and a failed one leaves it unavailable`() {
    `when`(repository.findByAssessmentIdAndStudentProfileId("a1", "s1")).thenReturn(
      listOf(evaluation("q1", true), evaluation("q2", status = EvaluationStatus.RUNNING)),
    )
    val pending = service.getResultSummary("s1", "a1", "s1")
    assertEquals(ResultSummaryStatus.PENDING, pending.status)
    assertNull(pending.percentage)

    `when`(repository.findByAssessmentIdAndStudentProfileId("a1", "s1")).thenReturn(
      listOf(evaluation("q1", true), evaluation("q2", status = EvaluationStatus.FAILED)),
    )
    assertEquals(ResultSummaryStatus.UNAVAILABLE, service.getResultSummary("s1", "a1", "s1").status)
  }

  @Test
  fun `faculty see each question of every student`() {
    `when`(repository.findByAssessmentId("a1")).thenReturn(
      listOf(evaluation("q1", true, true), evaluation("q2", true, false), evaluation("q1", false, studentProfileId = "s2")),
    )

    val summaries = service.getStudentResultSummaries("f1", "a1").associateBy { it.studentProfileId }

    assertEquals(75.0, summaries.getValue("s1").percentage)
    assertEquals(listOf(100.0, 50.0), summaries.getValue("s1").questions!!.map { it.percentage })
    assertEquals(listOf("Soma", "Média"), summaries.getValue("s1").questions!!.map { it.title })
    assertEquals(0.0, summaries.getValue("s2").percentage)
    assertEquals(listOf(EvaluationStatus.COMPLETED, null), summaries.getValue("s2").questions!!.map { it.status })
  }

  @Test
  fun `students cannot read the summaries of the others`() {
    assertThrows<NotFoundException> { service.getStudentResultSummaries("s1", "a1") }
    assertThrows<NotFoundException> { service.getResultSummary("s1", "a1", "s2") }
  }

  @Test
  fun `a student of an assessment that hides the score gets no percentage, faculty still do`() {
    `when`(assessmentApi.findAssessment("a1")).thenReturn(AssessmentView("a1", "c1", "owner", "PUBLISHED", studentsSeeScore = false))
    `when`(repository.findByAssessmentIdAndStudentProfileId("a1", "s1")).thenReturn(listOf(evaluation("q1", true)))

    val summary = service.getResultSummary("s1", "a1", "s1")
    assertEquals(ResultSummaryStatus.HIDDEN, summary.status)
    assertNull(summary.percentage)
    assertNull(service.getSubmissionResults("s1", "a1", "s1").single().percentage)

    assertEquals(50.0, service.getResultSummary("f1", "a1", "s1").percentage)
    assertEquals(100.0, service.getSubmissionResults("f1", "a1", "s1").single().percentage)
  }

  @Test
  fun `an assessment that waits for the grades shows the score once every question has one`() {
    `when`(assessmentApi.findAssessment("a1")).thenReturn(AssessmentView("a1", "c1", "owner", "PUBLISHED", scoringWaitsForGrades = true))
    `when`(repository.findByAssessmentIdAndStudentProfileId("a1", "s1")).thenReturn(listOf(evaluation("q1", true)))
    `when`(assessmentApi.isFullyGraded("a1", "s1")).thenReturn(false)

    assertEquals(ResultSummaryStatus.HIDDEN, service.getResultSummary("s1", "a1", "s1").status)
    assertNull(service.getSubmissionResults("s1", "a1", "s1").single().percentage)
    assertEquals(50.0, service.getResultSummary("f1", "a1", "s1").percentage)

    `when`(assessmentApi.isFullyGraded("a1", "s1")).thenReturn(true)

    assertEquals(50.0, service.getResultSummary("s1", "a1", "s1").percentage)
    assertEquals(100.0, service.getSubmissionResults("s1", "a1", "s1").single().percentage)
  }
}