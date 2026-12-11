package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentQuestion
import io.correcta.assessment.entities.AssessmentQuestionCriterion
import io.correcta.assessment.entities.AssessmentQuestionResult
import io.correcta.assessment.entities.AssessmentQuestionResultLog
import io.correcta.assessment.entities.AssessmentQuestionTestcaseType
import io.correcta.assessment.entities.AssessmentState
import io.correcta.assessment.entities.CodeDraft
import io.correcta.assessment.entities.ProgrammingLanguage
import io.correcta.assessment.models.request.CodeDraftRequest
import io.correcta.assessment.models.request.CreateAssessmentQuestionRequest
import io.correcta.assessment.models.request.UpdateAssessmentQuestionRequest
import io.correcta.assessment.repositories.AssessmentQuestionCriterionRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultLogRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultRepository
import io.correcta.assessment.repositories.AssessmentQuestionTestcaseRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.assessment.support.Fixtures.NOW
import io.correcta.assessment.support.Fixtures.assessment
import io.correcta.assessment.support.Fixtures.membership
import io.correcta.assessment.support.Fixtures.principal
import io.correcta.assessment.support.Fixtures.question
import io.correcta.assessment.support.Fixtures.testcase
import io.correcta.assessment.support.anyValue
import io.correcta.assessment.support.mock
import io.correcta.assessment.support.thenReturnFirstArgument
import io.correcta.assessment.support.whenever
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.exceptions.NotFoundException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import java.math.BigDecimal

class AssessmentQuestionServiceTest {

  private val questionRepository = mock<AssessmentQuestionRepository>()
  private val accessService = mock<AssessmentAccessService>()
  private val sessionRepository = mock<AssessmentSessionRepository>()
  private val testcaseRepository = mock<AssessmentQuestionTestcaseRepository>()

  private val resultRepository = mock<AssessmentQuestionResultRepository>()
  private val logRepository = mock<AssessmentQuestionResultLogRepository>()
  private val criterionRepository = mock<AssessmentQuestionCriterionRepository>()
  private val service = AssessmentQuestionService(
    questionRepository,
    accessService,
    sessionRepository,
    testcaseRepository,
    AssessmentQuestionReader(questionRepository, testcaseRepository, criterionRepository),
    resultRepository,
    logRepository,
    criterionRepository,
  )

  private val assessment = assessment()
  private val question = question(assessment)
  private val assessmentId = assessment.id!!

  @BeforeEach
  fun setUp() {
    whenever(accessService.findAssessmentWithVisibleQuestions(assessmentId)).thenReturn(assessment)
    whenever(accessService.findManageableAssessment(assessmentId)).thenReturn(assessment)
    whenever(questionRepository.findByIdAndAssessmentId(question.id!!, assessmentId)).thenReturn(question)
    whenever(questionRepository.save(anyValue<AssessmentQuestion>())).thenReturnFirstArgument {
      it.id = "question-new"
      it.createdAt = NOW
      it.updatedAt = NOW
    }
    whenever(questionRepository.saveAndFlush(anyValue<AssessmentQuestion>())).thenReturnFirstArgument()
  }

  private fun createRequest(
    title: String = "Soma",
    position: Int? = null,
    slug: String? = null,
    codeDrafts: List<CodeDraftRequest> = listOf(CodeDraftRequest(ProgrammingLanguage.C, "code", "harness")),
  ) = CreateAssessmentQuestionRequest(
    position = position,
    title = "  $title  ",
    slug = slug,
    statement = " Enunciado ",
    codeDrafts = codeDrafts,
    maximumGrade = BigDecimal("2.5"),
    allowCopyPasting = false,
  )

  private fun updateRequest(
    position: Int = 0,
    slug: String? = null,
    maximumGrade: String = "2.5",
  ) = UpdateAssessmentQuestionRequest(
    position = position,
    title = " Soma nova ",
    slug = slug,
    statement = " Novo enunciado ",
    codeDrafts = listOf(CodeDraftRequest(ProgrammingLanguage.C, "new code", "new harness")),
    maximumGrade = BigDecimal(maximumGrade),
    allowCopyPasting = false,
  )

  @Test
  fun `exposes its dependencies`() {
    assertSame(questionRepository, service.assessmentQuestionRepository)
    assertSame(accessService, service.assessmentAccessService)
    assertSame(sessionRepository, service.assessmentSessionRepository)
    assertSame(testcaseRepository, service.assessmentQuestionTestcaseRepository)
  }

  @Test
  fun `lists and reads questions, with harnesses for faculty only`() {
    whenever(questionRepository.findByAssessmentIdOrderByPositionAsc(assessmentId)).thenReturn(listOf(question))
    whenever(accessService.requireCohortMember("cohort-1")).thenReturn(membership(role = "STUDENT"))

    assertNull(service.getQuestions(assessmentId).single().codeDrafts.single().harness)

    whenever(accessService.requireCohortMember("cohort-1")).thenReturn(membership(role = "FACULTY"))

    assertEquals("harness", service.getQuestion(assessmentId, question.id!!).codeDrafts.single().harness)
    assertThrows<NotFoundException> { service.getQuestion(assessmentId, "missing") }
  }

  @Test
  fun `internal reads return the harness of the language, the chosen test cases and the criteria`() {
    val public = testcase(question)
    val evaluation = testcase(question, id = "testcase-2", position = 2, type = AssessmentQuestionTestcaseType.EVALUATION)
    whenever(testcaseRepository.findByQuestionIdOrderByPositionAsc(question.id!!)).thenReturn(listOf(public, evaluation))
    whenever(testcaseRepository.findByQuestionIdAndTypeInOrderByPositionAsc(question.id!!, listOf(AssessmentQuestionTestcaseType.EVALUATION)))
      .thenReturn(listOf(evaluation))
    val criterion = AssessmentQuestionCriterion(id = "criterion-1", question = question, title = "Recursive factorial", description = "Uses recursion", weight = 2.0, createdAt = NOW, updatedAt = NOW)
    whenever(criterionRepository.findByQuestionIdOrderByCreatedAtAsc(question.id!!)).thenReturn(listOf(criterion))

    val all = service.getQuestionView(assessmentId, question.id!!, ProgrammingLanguage.C, null)
    assertEquals("harness", all.harness)
    assertEquals(2, all.testcases.size)
    assertEquals(listOf("criterion-1"), all.criteria.map { it.id })
    assertEquals("Recursive factorial", all.criteria.single().title)
    assertEquals("Uses recursion", all.criteria.single().description)
    assertEquals(2.0, all.criteria.single().weight)
    assertEquals(2, service.getQuestionView(assessmentId, question.id!!, ProgrammingLanguage.C, emptyList()).testcases.size)

    val filtered = service.getQuestionView(assessmentId, question.id!!, ProgrammingLanguage.C, listOf(AssessmentQuestionTestcaseType.EVALUATION))
    assertEquals(listOf("testcase-2"), filtered.testcases.map { it.id })
    assertEquals("1 2", filtered.testcases.single().input)
  }

  @Test
  fun `internal reads reject languages the question does not allow`() {
    // C is the only language today, so a draft without a language stands for a draft in another language.
    val otherLanguage = CodeDraft(ProgrammingLanguage.C)
    CodeDraft::class.java.getDeclaredField("language").apply { isAccessible = true }.set(otherLanguage, null)
    question.codeDrafts.add(0, otherLanguage)
    question.codeDrafts.removeAt(1)
    assertThrows<NotFoundException> { service.getQuestionView(assessmentId, question.id!!, ProgrammingLanguage.C, null) }

    question.codeDrafts.clear()

    assertThrows<NotFoundException> { service.getQuestionView(assessmentId, question.id!!, ProgrammingLanguage.C, null) }
  }

  @Test
  fun `creates questions after the last one with a generated slug`() {
    whenever(questionRepository.findTopByAssessmentIdOrderByPositionDesc(assessmentId)).thenReturn(question(assessment, position = 4))
    whenever(questionRepository.existsByAssessmentIdAndSlug(assessmentId, "soma")).thenReturn(true)

    val created = service.createQuestion(assessmentId, createRequest())

    assertEquals(5, created.position)
    assertEquals("soma-2", created.slug)
    assertEquals("Soma", created.title)
    assertEquals("Enunciado", created.statement)
    assertEquals("harness", created.codeDrafts.single().harness)
  }

  @Test
  fun `the first question goes to position 0 and never takes a reserved slug`() {
    whenever(questionRepository.existsByAssessmentIdAndSlug(assessmentId, "new-2")).thenReturn(true)

    val created = service.createQuestion(assessmentId, createRequest(title = "New"))

    assertEquals(0, created.position)
    assertEquals("new-3", created.slug)
  }

  @Test
  fun `a given slug must be free and not reserved`() {
    assertEquals("livre", service.createQuestion(assessmentId, createRequest(slug = "livre")).slug)

    assertThrows<BadRequestException> { service.createQuestion(assessmentId, createRequest(slug = "new")) }

    whenever(questionRepository.existsByAssessmentIdAndSlug(assessmentId, "soma")).thenReturn(true)
    assertThrows<ConflictException> { service.createQuestion(assessmentId, createRequest(slug = "soma")) }
  }

  @Test
  fun `a given position must be free`() {
    whenever(questionRepository.findByAssessmentIdAndPosition(assessmentId, 0)).thenReturn(question)

    assertThrows<ConflictException> { service.createQuestion(assessmentId, createRequest(position = 0)) }
  }

  @Test
  fun `each language has one code draft`() {
    val drafts = listOf(CodeDraftRequest(ProgrammingLanguage.C), CodeDraftRequest(ProgrammingLanguage.C))

    assertThrows<BadRequestException> { service.createQuestion(assessmentId, createRequest(codeDrafts = drafts)) }
  }

  @Test
  fun `updates every field of a question`() {
    whenever(questionRepository.findByAssessmentIdAndPosition(assessmentId, 0)).thenReturn(question)

    val updated = service.updateQuestion(assessmentId, question.id!!, updateRequest(slug = "soma-nova"))

    assertEquals("Soma nova", updated.title)
    assertEquals("soma-nova", updated.slug)
    assertEquals("Novo enunciado", updated.statement)
    assertEquals("new code", updated.codeDrafts.single().code)
    assertEquals(false, updated.allowCopyPasting)
  }

  @Test
  fun `keeps the slug when it is omitted or unchanged and rejects taken slugs`() {
    assertEquals("soma", service.updateQuestion(assessmentId, question.id!!, updateRequest()).slug)
    assertEquals("soma", service.updateQuestion(assessmentId, question.id!!, updateRequest(slug = "soma")).slug)
    verify(questionRepository, never()).existsByAssessmentIdAndSlugAndIdNot(assessmentId, "soma", question.id!!)

    whenever(questionRepository.existsByAssessmentIdAndSlugAndIdNot(assessmentId, "outra", question.id!!)).thenReturn(true)
    assertThrows<ConflictException> { service.updateQuestion(assessmentId, question.id!!, updateRequest(slug = "outra")) }
  }

  @Test
  fun `moving to a taken position conflicts`() {
    whenever(questionRepository.findByAssessmentIdAndPosition(assessmentId, 1)).thenReturn(question(assessment, id = "question-2", position = 1))

    assertThrows<ConflictException> { service.updateQuestion(assessmentId, question.id!!, updateRequest(position = 1)) }
  }

  @Test
  fun `a new maximum grade rescales the given scores by the same ratio and logs them`() {
    whenever(accessService.getAuthenticatedProfile()).thenReturn(principal("faculty-a"))
    val full = AssessmentQuestionResult(id = "result-a", question = question, studentProfileId = "student-a", score = BigDecimal("2.50"))
    val half = AssessmentQuestionResult(id = "result-b", question = question, studentProfileId = "student-b", score = BigDecimal("1.25"))
    val third = AssessmentQuestionResult(id = "result-c", question = question, studentProfileId = "student-c", score = BigDecimal("0.83"))
    val ungraded = AssessmentQuestionResult(id = "result-d", question = question, studentProfileId = "student-d", comment = "Sem envio.")
    whenever(resultRepository.findAllByQuestionId(question.id!!)).thenReturn(listOf(full, half, third, ungraded))
    whenever(resultRepository.save(anyValue<AssessmentQuestionResult>())).thenReturnFirstArgument()
    whenever(logRepository.save(anyValue<AssessmentQuestionResultLog>())).thenReturnFirstArgument()
    whenever(sessionRepository.existsByAssessmentId(assessmentId)).thenReturn(true)

    assertEquals(BigDecimal("5"), service.updateQuestion(assessmentId, question.id!!, updateRequest(maximumGrade = "5")).maximumGrade)

    assertEquals(listOf(BigDecimal("5.00"), BigDecimal("2.50"), BigDecimal("1.66"), null), listOf(full, half, third, ungraded).map { it.score })
    verify(logRepository, times(3)).save(anyValue<AssessmentQuestionResultLog>())

    service.updateQuestion(assessmentId, question.id!!, updateRequest(maximumGrade = "2.5"))

    assertEquals(listOf(BigDecimal("2.50"), BigDecimal("1.25"), BigDecimal("0.83")), listOf(full, half, third).map { it.score })
  }

  @Test
  fun `an unchanged maximum grade leaves the scores alone`() {
    service.updateQuestion(assessmentId, question.id!!, updateRequest(maximumGrade = "2.50"))

    verify(resultRepository, never()).findAllByQuestionId(anyValue())
  }

  @Test
  fun `a maximum grade of 0 makes every score 0`() {
    whenever(accessService.getAuthenticatedProfile()).thenReturn(principal("faculty-a"))
    val graded = AssessmentQuestionResult(id = "result-a", question = question, studentProfileId = "student-a", score = BigDecimal("2.00"))
    whenever(resultRepository.findAllByQuestionId(question.id!!)).thenReturn(listOf(graded))
    whenever(resultRepository.save(anyValue<AssessmentQuestionResult>())).thenReturnFirstArgument()
    whenever(logRepository.save(anyValue<AssessmentQuestionResultLog>())).thenReturnFirstArgument()

    service.updateQuestion(assessmentId, question.id!!, updateRequest(maximumGrade = "0"))

    assertEquals(0, graded.score!!.signum())
  }

  @Test
  fun `updating an unknown question is not found`() {
    assertThrows<NotFoundException> { service.updateQuestion(assessmentId, "missing", updateRequest()) }
  }

  @Test
  fun `deletes questions of drafts and keeps one question in published assessments`() {
    service.deleteQuestion(assessmentId, question.id!!)
    verify(questionRepository).delete(question)

    assessment.state = AssessmentState.PUBLISHED
    whenever(questionRepository.countByAssessmentId(assessmentId)).thenReturn(1L)
    assertThrows<ConflictException> { service.deleteQuestion(assessmentId, question.id!!) }

    whenever(questionRepository.countByAssessmentId(assessmentId)).thenReturn(2L)
    service.deleteQuestion(assessmentId, question.id!!)
  }

  @Test
  fun `questions are not deleted after students start`() {
    whenever(sessionRepository.existsByAssessmentId(assessmentId)).thenReturn(true)

    assertThrows<ConflictException> { service.deleteQuestion(assessmentId, question.id!!) }
  }
}