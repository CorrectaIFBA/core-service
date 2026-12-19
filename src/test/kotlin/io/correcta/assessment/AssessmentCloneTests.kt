package io.correcta.assessment

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.entities.Assessment
import io.correcta.assessment.entities.AssessmentParameters
import io.correcta.assessment.entities.AssessmentQuestion
import io.correcta.assessment.entities.AssessmentQuestionCriterion
import io.correcta.assessment.entities.AssessmentQuestionTestcase
import io.correcta.assessment.entities.AssessmentQuestionTestcaseType
import io.correcta.assessment.entities.AssessmentSession
import io.correcta.assessment.entities.AssessmentState
import io.correcta.assessment.entities.CodeDraft
import io.correcta.assessment.entities.ProgrammingLanguage
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentQuestionCriterionRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionTestcaseRepository
import io.correcta.assessment.repositories.AssessmentRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@ActiveProfiles("test")
@SpringBootTest
@Transactional
class AssessmentCloneTests(
  @Autowired val assessmentApi: AssessmentApi,
  @Autowired val assessmentRepository: AssessmentRepository,
  @Autowired val assessmentParametersRepository: AssessmentParametersRepository,
  @Autowired val assessmentQuestionRepository: AssessmentQuestionRepository,
  @Autowired val assessmentQuestionTestcaseRepository: AssessmentQuestionTestcaseRepository,
  @Autowired val assessmentQuestionCriterionRepository: AssessmentQuestionCriterionRepository,
  @Autowired val assessmentSessionRepository: AssessmentSessionRepository,
) {

  @Test
  fun `copies assessments as drafts without due date, keeping content but not sessions`() {
    val source = assessmentRepository.save(
      Assessment(
        ownerProfileId = "faculty-source",
        cohortId = "clone-source",
        title = "Lista 1",
        slug = "lista-1",
        description = "Vetores",
        state = AssessmentState.PUBLISHED,
        dueDate = Instant.parse("2026-06-01T12:00:00Z"),
      ),
    )
    assessmentParametersRepository.save(AssessmentParameters(assessment = source, maximumTimeAllowed = 90, showAssignedGrades = false))
    val question = assessmentQuestionRepository.save(
      AssessmentQuestion(
        assessment = source,
        position = 1,
        title = "Soma",
        slug = "soma",
        statement = "Some dois números.",
        codeDrafts = mutableListOf(CodeDraft(ProgrammingLanguage.C, "int main() {}", "// harness")),
        maximumGrade = BigDecimal("2.50"),
        allowCopyPasting = false,
      ),
    )
    assessmentQuestionTestcaseRepository.save(
      AssessmentQuestionTestcase(
        question = question,
        position = 1,
        input = "1 2",
        expectedOutput = "3",
        timeLimitSeconds = 2,
        memoryLimitMB = 64,
        type = AssessmentQuestionTestcaseType.entries.first(),
      ),
    )
    assessmentQuestionCriterionRepository.save(
      AssessmentQuestionCriterion(question = question, title = "Legibilidade", description = "Nomes claros.", weight = 0.4),
    )
    assessmentSessionRepository.save(AssessmentSession(assessment = source, studentProfileId = "student-a", startedAt = Instant.now()))

    assessmentApi.cloneCohortAssessments("clone-source", "clone-target", "faculty-target")

    val copy = assessmentRepository.findByCohortIdOrderByCreatedAtAsc("clone-target").single()
    assertNotEquals(source.id, copy.id)
    assertEquals("faculty-target", copy.ownerProfileId)
    assertEquals("Lista 1", copy.title)
    assertEquals("lista-1", copy.slug)
    assertEquals("Vetores", copy.description)
    assertEquals(AssessmentState.DRAFT, copy.state)
    assertNull(copy.dueDate)

    val parameters = assessmentParametersRepository.findByAssessmentId(copy.id!!)!!
    assertEquals(90, parameters.maximumTimeAllowed)
    assertEquals(false, parameters.showAssignedGrades)

    val questionCopy = assessmentQuestionRepository.findByAssessmentIdOrderByPositionAsc(copy.id!!).single()
    assertNotEquals(question.id, questionCopy.id)
    assertEquals("Soma", questionCopy.title)
    assertEquals(BigDecimal("2.50"), questionCopy.maximumGrade)
    assertEquals(false, questionCopy.allowCopyPasting)
    assertEquals("// harness", questionCopy.codeDrafts.single().harness)

    val testcase = assessmentQuestionTestcaseRepository.findByQuestionIdOrderByPositionAsc(questionCopy.id!!).single()
    assertEquals("1 2", testcase.input)
    assertEquals("3", testcase.expectedOutput)
    assertEquals(64, testcase.memoryLimitMB)

    val criterion = assessmentQuestionCriterionRepository.findByQuestionIdOrderByCreatedAtAsc(questionCopy.id!!).single()
    assertEquals("Legibilidade", criterion.title)
    assertEquals(0.4, criterion.weight)

    assertTrue(assessmentSessionRepository.findAll().none { it.assessment.id == copy.id })
  }
}