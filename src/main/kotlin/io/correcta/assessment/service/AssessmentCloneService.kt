package io.correcta.assessment.service

import io.correcta.assessment.entities.Assessment
import io.correcta.assessment.entities.AssessmentParameters
import io.correcta.assessment.entities.AssessmentQuestion
import io.correcta.assessment.entities.AssessmentQuestionCriterion
import io.correcta.assessment.entities.AssessmentQuestionTestcase
import io.correcta.assessment.entities.AssessmentState
import io.correcta.assessment.entities.CodeDraft
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentQuestionCriterionRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionTestcaseRepository
import io.correcta.assessment.repositories.AssessmentRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Copies a cohort's assessments into another cohort, with their rules, questions, starting code, test cases and criteria.
 * Sessions, grades and the parameter history stay with the original, and each copy starts as a draft with no due date.
 */
@Service
class AssessmentCloneService(
  val assessmentRepository: AssessmentRepository,
  val assessmentParametersRepository: AssessmentParametersRepository,
  val assessmentQuestionRepository: AssessmentQuestionRepository,
  val assessmentQuestionTestcaseRepository: AssessmentQuestionTestcaseRepository,
  val assessmentQuestionCriterionRepository: AssessmentQuestionCriterionRepository,
) {

  /** Copies every assessment of [sourceCohortId] into [targetCohortId] and gives the copies to [ownerProfileId]. */
  @Transactional
  fun cloneCohortAssessments(sourceCohortId: String, targetCohortId: String, ownerProfileId: String) {
    assessmentRepository.findByCohortIdOrderByCreatedAtAsc(sourceCohortId).forEach { source ->
      cloneAssessment(source, targetCohortId, ownerProfileId)
    }
  }

  private fun cloneAssessment(source: Assessment, targetCohortId: String, ownerProfileId: String) {
    val copy = assessmentRepository.save(
      Assessment(
        ownerProfileId = ownerProfileId,
        cohortId = targetCohortId,
        title = source.title,
        slug = source.slug,
        description = source.description,
        state = AssessmentState.DRAFT,
        dueDate = null,
      ),
    )

    assessmentParametersRepository.findByAssessmentId(source.id!!)?.let { parameters ->
      assessmentParametersRepository.save(
        AssessmentParameters(
          assessment = copy,
          canBeSubmittedAfterDueDate = parameters.canBeSubmittedAfterDueDate,
          maximumTimeAllowed = parameters.maximumTimeAllowed,
          showCompilationErrors = parameters.showCompilationErrors,
          canViewDefinitiveTestcaseScoringAfterSubmission = parameters.canViewDefinitiveTestcaseScoringAfterSubmission,
          showTestcaseScoringOnlyAfterGrading = parameters.showTestcaseScoringOnlyAfterGrading,
          showAssignedGrades = parameters.showAssignedGrades,
        ),
      )
    }

    assessmentQuestionRepository.findByAssessmentIdOrderByPositionAsc(source.id!!).forEach { question ->
      cloneQuestion(question, copy)
    }
  }

  private fun cloneQuestion(source: AssessmentQuestion, assessment: Assessment) {
    val copy = assessmentQuestionRepository.save(
      AssessmentQuestion(
        assessment = assessment,
        position = source.position,
        title = source.title,
        slug = source.slug,
        statement = source.statement,
        codeDrafts = source.codeDrafts.map { CodeDraft(it.language, it.code, it.harness) }.toMutableList(),
        maximumGrade = source.maximumGrade,
        allowCopyPasting = source.allowCopyPasting,
      ),
    )

    assessmentQuestionTestcaseRepository.saveAll(
      assessmentQuestionTestcaseRepository.findByQuestionIdOrderByPositionAsc(source.id!!).map { testcase ->
        AssessmentQuestionTestcase(
          question = copy,
          position = testcase.position,
          input = testcase.input,
          expectedOutput = testcase.expectedOutput,
          timeLimitSeconds = testcase.timeLimitSeconds,
          memoryLimitMB = testcase.memoryLimitMB,
          type = testcase.type,
        )
      },
    )

    assessmentQuestionCriterionRepository.findByQuestionIdOrderByCreatedAtAsc(source.id!!).forEach { criterion ->
      assessmentQuestionCriterionRepository.save(
        AssessmentQuestionCriterion(
          question = copy,
          title = criterion.title,
          description = criterion.description,
          weight = criterion.weight,
        ),
      )
    }
  }
}