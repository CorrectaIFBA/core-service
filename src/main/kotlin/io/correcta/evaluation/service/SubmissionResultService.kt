package io.correcta.evaluation.service

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.AssessmentQuestionSummaryView
import io.correcta.assessment.api.AssessmentView
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.core.exceptions.NotFoundException
import io.correcta.evaluation.entities.Evaluation
import io.correcta.evaluation.entities.EvaluationStatus
import io.correcta.evaluation.models.response.GetResultSummaryResponse
import io.correcta.evaluation.models.response.GetSubmissionResultResponse
import io.correcta.evaluation.models.response.ResultSummaryStatus
import io.correcta.evaluation.repositories.EvaluationRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Reads the final evaluations of a student's submissions, for the student and for the cohort's faculty.
 * A student sees the percentages only when the assessment lets them see their score and, when the assessment waits
 * for the grades, once every question of their attempt has a grade.
 */
@Service
class SubmissionResultService(
  val assessmentApi: AssessmentApi,
  val cohortMembershipApi: CohortMembershipApi,
  val evaluationRepository: EvaluationRepository,
) {

  /** One result per question the student submitted: the evaluation of the highest submitted revision. */
  @Transactional(readOnly = true)
  fun getSubmissionResults(authenticatedProfileId: String, assessmentId: String, targetProfileId: String): List<GetSubmissionResultResponse> {
    val reader = requireReadable(authenticatedProfileId, assessmentId, targetProfileId)

    return latestByQuestion(evaluationRepository.findByAssessmentIdAndStudentProfileId(assessmentId, targetProfileId))
      .values
      .map { GetSubmissionResultResponse.fromEvaluation(it, reader.isFaculty, reader.showsScore) }
  }

  /** The result of one student's attempt, averaged over every question of the assessment. */
  @Transactional(readOnly = true)
  fun getResultSummary(authenticatedProfileId: String, assessmentId: String, targetProfileId: String): GetResultSummaryResponse {
    val reader = requireReadable(authenticatedProfileId, assessmentId, targetProfileId)

    if (!reader.showsScore) {
      return GetResultSummaryResponse(targetProfileId, ResultSummaryStatus.HIDDEN, percentage = null, questions = null)
    }

    val evaluations = evaluationRepository.findByAssessmentIdAndStudentProfileId(assessmentId, targetProfileId)

    return summarize(targetProfileId, assessmentApi.findQuestions(assessmentId), latestByQuestion(evaluations), reader.isFaculty)
  }

  /** Faculty only: the result of every student with a final evaluation in the assessment. */
  @Transactional(readOnly = true)
  fun getStudentResultSummaries(authenticatedProfileId: String, assessmentId: String): List<GetResultSummaryResponse> {
    if (!access(authenticatedProfileId, assessmentId).second.isFaculty()) {
      throw NotFoundException("Só os docentes da turma veem os resultados de todos os estudantes da avaliação $assessmentId.")
    }

    val questions = assessmentApi.findQuestions(assessmentId)

    return evaluationRepository.findByAssessmentId(assessmentId)
      .groupBy { it.studentProfileId }
      .map { (studentProfileId, evaluations) -> summarize(studentProfileId, questions, latestByQuestion(evaluations), isFaculty = true) }
  }

  /** What the caller may read: faculty read everything; a student reads the percentages only when the assessment releases them. */
  private class Reader(val isFaculty: Boolean, val showsScore: Boolean)

  /** Throws `NotFoundException` when the caller cannot see [targetProfileId]'s results. */
  private fun requireReadable(authenticatedProfileId: String, assessmentId: String, targetProfileId: String): Reader {
    val (assessment, membership) = access(authenticatedProfileId, assessmentId)
    val isFaculty = membership.isFaculty()
    val isTheOwnerStudent = authenticatedProfileId == targetProfileId

    if (!isTheOwnerStudent && !isFaculty) {
      throw NotFoundException("O usuário autenticado não pode ver os resultados do perfil $targetProfileId na avaliação $assessmentId.")
    }

    val isScoreReleased = assessment.studentsSeeScore &&
      (!assessment.scoringWaitsForGrades || assessmentApi.isFullyGraded(assessmentId, targetProfileId))

    return Reader(isFaculty = isFaculty, showsScore = isFaculty || isScoreReleased)
  }

  /** The assessment and the caller's membership in its cohort. */
  private fun access(authenticatedProfileId: String, assessmentId: String): Pair<AssessmentView, CohortMembershipView> {
    val assessment = assessmentApi.findAssessment(assessmentId)
      ?: throw NotFoundException("Avaliação $assessmentId não encontrada.")

    val membership = assessment.cohortId?.let { cohortMembershipApi.findCurrentMembership(it, authenticatedProfileId) }
      ?: throw NotFoundException("O usuário autenticado não pertence à turma da avaliação $assessmentId.")

    return assessment to membership
  }

  /** The evaluation of the highest submitted revision of each question. */
  private fun latestByQuestion(evaluations: List<Evaluation>): Map<String, Evaluation> = evaluations
    .groupBy { it.questionId }
    .mapValues { (_, questionEvaluations) -> questionEvaluations.maxWith(compareBy({ it.revision }, { it.createdAt })) }

  private fun summarize(
    studentProfileId: String,
    questions: List<AssessmentQuestionSummaryView>,
    latestByQuestionId: Map<String, Evaluation>,
    isFaculty: Boolean,
  ): GetResultSummaryResponse {
    val entries = questions.map { question ->
      val evaluation = latestByQuestionId[question.id]

      GetResultSummaryResponse.Question(
        questionId = question.id,
        position = question.position,
        title = question.title,
        status = evaluation?.status,
        percentage = if (evaluation == null) 0.0 else GetSubmissionResultResponse.percentageOf(evaluation),
      )
    }

    val isPending = entries.any { it.status in RUNNING_STATUSES }
    val status = when {
      isPending -> ResultSummaryStatus.PENDING
      entries.isEmpty() || entries.any { it.percentage == null } -> ResultSummaryStatus.UNAVAILABLE
      else -> ResultSummaryStatus.READY
    }

    return GetResultSummaryResponse(
      studentProfileId = studentProfileId,
      status = status,
      percentage = if (status == ResultSummaryStatus.READY) entries.sumOf { it.percentage!! } / entries.size else null,
      questions = if (isFaculty) entries else null,
    )
  }

  companion object {
    private val RUNNING_STATUSES = setOf(EvaluationStatus.QUEUED, EvaluationStatus.RUNNING)
  }
}