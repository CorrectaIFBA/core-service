package io.correcta.assessment.api.impl

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentQuestionSummaryView
import io.correcta.assessment.api.AssessmentQuestionView
import io.correcta.assessment.api.AssessmentView
import io.correcta.assessment.api.SessionSubmissionStatusView
import io.correcta.assessment.entities.AssessmentQuestionTestcaseType
import io.correcta.assessment.entities.ProgrammingLanguage
import io.correcta.assessment.service.AssessmentCloneService
import io.correcta.assessment.service.AssessmentQuestionResultService
import io.correcta.assessment.service.AssessmentQuestionService
import io.correcta.assessment.service.AssessmentService
import io.correcta.assessment.service.AssessmentSessionService
import io.correcta.core.exceptions.NotFoundException
import org.springframework.stereotype.Component

/** [AssessmentApi] backed by the assessment services. No access check: the calling module checks access. */
@Component
class AssessmentApiImpl(
  private val assessmentService: AssessmentService,
  private val assessmentSessionService: AssessmentSessionService,
  private val assessmentQuestionService: AssessmentQuestionService,
  private val assessmentQuestionResultService: AssessmentQuestionResultService,
  private val assessmentCloneService: AssessmentCloneService,
) : AssessmentApi {

  override fun findAssessment(assessmentId: String): AssessmentView? = assessmentService.findAssessmentView(assessmentId)

  override fun getSessionSubmissionStatus(assessmentId: String, studentProfileId: String): SessionSubmissionStatusView = assessmentSessionService.getSubmissionStatus(assessmentId, studentProfileId)

  override fun getQuestion(assessmentId: String, questionId: String, language: String, types: Collection<String>?): AssessmentQuestionView {
    val programmingLanguage = ProgrammingLanguage.entries.find { it.name.equals(language, ignoreCase = true) }
      ?: throw NotFoundException("A questão não aceita a linguagem $language.")

    return assessmentQuestionService.getQuestionView(
      assessmentId,
      questionId,
      programmingLanguage,
      types?.map { AssessmentQuestionTestcaseType.valueOf(it) },
    )
  }

  override fun findQuestions(assessmentId: String): List<AssessmentQuestionSummaryView> = assessmentQuestionService.getQuestionSummaryViews(assessmentId)

  override fun isFullyGraded(assessmentId: String, studentProfileId: String): Boolean = assessmentQuestionResultService.isFullyGraded(assessmentId, studentProfileId)

  override fun clearStudentGrades(assessmentId: String, studentProfileId: String, actorProfileId: String) {
    assessmentQuestionResultService.clearStudentGrades(assessmentId, studentProfileId, actorProfileId)
  }

  override fun cloneCohortAssessments(sourceCohortId: String, targetCohortId: String, ownerProfileId: String) {
    assessmentCloneService.cloneCohortAssessments(sourceCohortId, targetCohortId, ownerProfileId)
  }
}