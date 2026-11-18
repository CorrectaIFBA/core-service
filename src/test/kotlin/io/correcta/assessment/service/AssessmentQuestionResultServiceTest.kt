package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentQuestionResult
import io.correcta.assessment.entities.AssessmentQuestionResultLog
import io.correcta.assessment.models.request.GradeAssessmentQuestionResultRequest
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultLogRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.assessment.support.Fixtures.NOW
import io.correcta.assessment.support.Fixtures.assessment
import io.correcta.assessment.support.Fixtures.membership
import io.correcta.assessment.support.Fixtures.parameters
import io.correcta.assessment.support.Fixtures.principal
import io.correcta.assessment.support.Fixtures.question
import io.correcta.assessment.support.Fixtures.session
import io.correcta.assessment.support.anyValue
import io.correcta.assessment.support.mock
import io.correcta.assessment.support.thenReturnFirstArgument
import io.correcta.assessment.support.whenever
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ForbiddenException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.security.ScopeEvaluatorComponent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import java.math.BigDecimal
import java.time.Clock
import java.time.ZoneOffset
import java.util.Optional

class AssessmentQuestionResultServiceTest {

  private val resultRepository = mock<AssessmentQuestionResultRepository>()
  private val logRepository = mock<AssessmentQuestionResultLogRepository>()
  private val questionRepository = mock<AssessmentQuestionRepository>()
  private val parametersRepository = mock<AssessmentParametersRepository>()
  private val sessionRepository = mock<AssessmentSessionRepository>()
  private val accessService = mock<AssessmentAccessService>()
  private val questionReader = mock<AssessmentQuestionReader>()
  private val scopeEvaluator = mock<ScopeEvaluatorComponent>()
  private val service = AssessmentQuestionResultService(
    resultRepository,
    logRepository,
    questionRepository,
    parametersRepository,
    sessionRepository,
    accessService,
    questionReader,
    scopeEvaluator,
    Clock.fixed(NOW, ZoneOffset.UTC),
  )

  private val assessment = assessment()
  private val question = question(assessment, maximumGrade = BigDecimal("2.5"))

  @BeforeEach
  fun setUp() {
    whenever(scopeEvaluator.currentProfile()).thenReturn(principal("faculty-a"))
    whenever(accessService.findReadableAssessmentWithMembership("assessment-1")).thenReturn(assessment to membership())
    whenever(questionReader.getQuestionOfAssessment("assessment-1", "question-1")).thenReturn(question)
    whenever(sessionRepository.findByAssessmentIdAndStudentProfileId("assessment-1", "student-a")).thenReturn(session(assessment))
    whenever(resultRepository.saveAndFlush(anyValue<AssessmentQuestionResult>())).thenReturnFirstArgument {
      it.id = it.id ?: "result-1"
      it.createdAt = NOW
      it.updatedAt = NOW
    }
    whenever(logRepository.save(anyValue<AssessmentQuestionResultLog>())).thenReturnFirstArgument()
  }

  @Test
  fun `the first grade creates the result, signs it and logs it`() {
    whenever(resultRepository.findByQuestionIdAndStudentProfileId("question-1", "student-a")).thenReturn(Optional.empty())

    val response = service.gradeResult("assessment-1", "question-1", "student-a", GradeAssessmentQuestionResultRequest(BigDecimal("2.00"), "  Bom.  "))

    assertEquals(BigDecimal("2.00"), response.score)
    assertEquals("Bom.", response.comment)
    assertEquals("faculty-a", response.gradedByProfileId)
    assertEquals(NOW.toString(), response.gradedAt)
    verify(logRepository).save(anyValue<AssessmentQuestionResultLog>())
  }

  @Test
  fun `a grade above the question's maximum is refused`() {
    assertThrows<BadRequestException> {
      service.gradeResult("assessment-1", "question-1", "student-a", GradeAssessmentQuestionResultRequest(BigDecimal("3"), null))
    }
    verify(resultRepository, never()).saveAndFlush(anyValue<AssessmentQuestionResult>())
  }

  @Test
  fun `a student who never started cannot be graded`() {
    whenever(sessionRepository.findByAssessmentIdAndStudentProfileId("assessment-1", "student-b")).thenReturn(null)

    assertThrows<NotFoundException> {
      service.gradeResult("assessment-1", "question-1", "student-b", GradeAssessmentQuestionResultRequest(BigDecimal("1"), null))
    }
  }

  @Test
  fun `a student reads their grades only when the assessment shows them`() {
    whenever(scopeEvaluator.currentProfile()).thenReturn(principal("student-a"))
    whenever(accessService.findReadableAssessmentWithMembership("assessment-1")).thenReturn(assessment to membership(role = "STUDENT"))
    whenever(resultRepository.findAllByQuestion_Assessment_IdAndStudentProfileId("assessment-1", "student-a")).thenReturn(emptyList())
    val hidden = parameters(assessment).apply { showAssignedGrades = false }
    whenever(parametersRepository.findByAssessmentId("assessment-1")).thenReturn(hidden)

    assertThrows<NotFoundException> { service.getStudentResults("assessment-1", "student-a") }

    hidden.showAssignedGrades = true

    assertEquals(emptyList<Any>(), service.getStudentResults("assessment-1", "student-a"))
  }

  @Test
  fun `the attempt is fully graded once every question has a score`() {
    whenever(questionRepository.countByAssessmentId("assessment-1")).thenReturn(2)
    whenever(resultRepository.countByQuestion_Assessment_IdAndStudentProfileIdAndScoreIsNotNull("assessment-1", "student-a")).thenReturn(1)

    assertFalse(service.isFullyGraded("assessment-1", "student-a"))

    whenever(resultRepository.countByQuestion_Assessment_IdAndStudentProfileIdAndScoreIsNotNull("assessment-1", "student-a")).thenReturn(2)

    assertTrue(service.isFullyGraded("assessment-1", "student-a"))
  }

  @Test
  fun `faculty list the grades of every student, students cannot`() {
    whenever(resultRepository.findAllByQuestion_Assessment_Id("assessment-1")).thenReturn(emptyList())

    assertEquals(emptyList<Any>(), service.getAssessmentResults("assessment-1"))

    whenever(accessService.findReadableAssessmentWithMembership("assessment-1")).thenReturn(assessment to membership(role = "STUDENT"))

    assertThrows<ForbiddenException> { service.getAssessmentResults("assessment-1") }
  }
}