package io.correcta.assessment.service

import io.correcta.assessment.entities.Assessment
import io.correcta.assessment.entities.AssessmentQuestionResult
import io.correcta.assessment.models.request.GradeAssessmentQuestionResultRequest
import io.correcta.assessment.models.response.GetAssessmentQuestionResultLogResponse
import io.correcta.assessment.models.response.GetAssessmentQuestionResultResponse
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultLogRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ForbiddenException
import io.correcta.core.exceptions.InternalServerErrorException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.security.ProfilePrincipal
import io.correcta.core.security.ScopeEvaluatorComponent
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

/**
 * Business rules of the scores and faculty comments of the questions.
 * A student reads their own grades only when the assessment shows them (`showAssignedGrades`).
 */
@Service
class AssessmentQuestionResultService(
  val assessmentQuestionResultRepository: AssessmentQuestionResultRepository,
  val assessmentQuestionResultLogRepository: AssessmentQuestionResultLogRepository,
  val assessmentQuestionRepository: AssessmentQuestionRepository,
  val assessmentParametersRepository: AssessmentParametersRepository,
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentAccessService: AssessmentAccessService,
  val assessmentQuestionReader: AssessmentQuestionReader,
  val scopeEvaluator: ScopeEvaluatorComponent,
  val clock: Clock,
) {

  /** Lists the results of every student in the question. Faculty only. */
  @Transactional(readOnly = true)
  fun getResults(assessmentId: String, questionId: String): List<GetAssessmentQuestionResultResponse> {
    val assessment = requireFaculty(assessmentId)
    val question = assessmentQuestionReader.getQuestionOfAssessment(assessment.id!!, questionId)

    return assessmentQuestionResultRepository
      .findAllByQuestionId(question.id!!)
      .map { GetAssessmentQuestionResultResponse.fromResult(it) }
  }

  /** Lists the results of every student in every question of the assessment. Faculty only. */
  @Transactional(readOnly = true)
  fun getAssessmentResults(assessmentId: String): List<GetAssessmentQuestionResultResponse> {
    val assessment = requireFaculty(assessmentId)

    return assessmentQuestionResultRepository
      .findAllByQuestion_Assessment_Id(assessment.id!!)
      .map { GetAssessmentQuestionResultResponse.fromResult(it) }
  }

  /** Returns the result of one student in the question. Faculty, or the student itself when the grades are shown. */
  @Transactional(readOnly = true)
  fun getResult(assessmentId: String, questionId: String, studentProfileId: String): GetAssessmentQuestionResultResponse {
    val assessment = requireReadableGrades(assessmentId, studentProfileId)
    val question = assessmentQuestionReader.getQuestionOfAssessment(assessment.id!!, questionId)

    val result = assessmentQuestionResultRepository
      .findByQuestionIdAndStudentProfileId(question.id!!, studentProfileId)
      .orElseThrow { NotFoundException("Resultado da questão não encontrado.") }

    return GetAssessmentQuestionResultResponse.fromResult(result)
  }

  /** The results of one student in every question of the assessment. Faculty, or the student itself when the grades are shown. */
  @Transactional(readOnly = true)
  fun getStudentResults(assessmentId: String, studentProfileId: String): List<GetAssessmentQuestionResultResponse> {
    val assessment = requireReadableGrades(assessmentId, studentProfileId)

    return assessmentQuestionResultRepository
      .findAllByQuestion_Assessment_IdAndStudentProfileId(assessment.id!!, studentProfileId)
      .sortedBy { it.question.position }
      .map { GetAssessmentQuestionResultResponse.fromResult(it) }
  }

  /**
   * Sets the score and comment of one student in the question, and logs the change. Creates the result on the first
   * grade. The student must have started the assessment, and the score cannot exceed the question's maximum grade.
   * Faculty only.
   */
  @Transactional
  fun gradeResult(
    assessmentId: String,
    questionId: String,
    studentProfileId: String,
    request: GradeAssessmentQuestionResultRequest,
  ): GetAssessmentQuestionResultResponse {
    val authenticatedProfile = getAuthenticatedProfile()
    val assessment = requireFaculty(assessmentId)
    val question = assessmentQuestionReader.getQuestionOfAssessment(assessment.id!!, questionId)

    if (assessmentSessionRepository.findByAssessmentIdAndStudentProfileId(assessment.id!!, studentProfileId) == null) {
      throw NotFoundException("O estudante ainda não iniciou esta atividade.")
    }

    val score = request.score

    if (score != null && score > question.maximumGrade) {
      throw BadRequestException("A nota deve ser no máximo ${question.maximumGrade.stripTrailingZeros().toPlainString()}.")
    }

    val result = assessmentQuestionResultRepository
      .findByQuestionIdAndStudentProfileId(question.id!!, studentProfileId)
      .orElseGet { AssessmentQuestionResult(question = question, studentProfileId = studentProfileId) }

    result.score = score
    result.comment = request.comment?.trim()?.takeIf { it.isNotEmpty() }
    result.gradedByProfileId = authenticatedProfile.profileId
    result.gradedAt = clock.instant()

    val updatedResult = assessmentQuestionResultRepository.saveAndFlush(result)

    assessmentQuestionResultLogRepository.save(
      GetAssessmentQuestionResultLogResponse.toLogEntry(updatedResult, authenticatedProfile.profileId),
    )

    return GetAssessmentQuestionResultResponse.fromResult(updatedResult)
  }

  /** Lists the change history of the result of one student in the question, newest first. Faculty only. */
  @Transactional(readOnly = true)
  fun getResultLogs(
    assessmentId: String,
    questionId: String,
    studentProfileId: String,
  ): List<GetAssessmentQuestionResultLogResponse> {
    val assessment = requireFaculty(assessmentId)
    val question = assessmentQuestionReader.getQuestionOfAssessment(assessment.id!!, questionId)

    val logs = assessmentQuestionResultLogRepository.findAllByAssessmentIdAndQuestionIdAndStudentProfileId(assessment.id!!, question.id!!, studentProfileId)

    return logs.map { GetAssessmentQuestionResultLogResponse.fromLog(it) }
  }

  /** Lists the change history of the results of one student in every question, newest first. Faculty only. */
  @Transactional(readOnly = true)
  fun getStudentResultLogs(assessmentId: String, studentProfileId: String): List<GetAssessmentQuestionResultLogResponse> {
    val assessment = requireFaculty(assessmentId)

    return assessmentQuestionResultLogRepository
      .findAllByAssessmentIdAndStudentProfileId(assessment.id!!, studentProfileId)
      .map { GetAssessmentQuestionResultLogResponse.fromLog(it) }
  }

  /**
   * Clears the score and comment of every graded question of [studentProfileId], and logs each change as made by
   * [actorProfileId]. Returns how many grades were cleared. No access checks: callers check the actor is faculty.
   */
  @Transactional
  fun clearStudentGrades(assessmentId: String, studentProfileId: String, actorProfileId: String): Int {
    val graded = assessmentQuestionResultRepository
      .findAllByQuestion_Assessment_IdAndStudentProfileId(assessmentId, studentProfileId)
      .filter { it.score != null || it.comment != null }
    val now = clock.instant()

    for (result in graded) {
      result.score = null
      result.comment = null
      result.gradedByProfileId = actorProfileId
      result.gradedAt = now

      assessmentQuestionResultLogRepository.save(
        GetAssessmentQuestionResultLogResponse.toLogEntry(assessmentQuestionResultRepository.saveAndFlush(result), actorProfileId),
      )
    }

    return graded.size
  }

  /** Whether every question of the assessment has a score for [studentProfileId]. No access checks: internal use only. */
  @Transactional(readOnly = true)
  fun isFullyGraded(assessmentId: String, studentProfileId: String): Boolean {
    val questionCount = assessmentQuestionRepository.countByAssessmentId(assessmentId)
    val gradedCount = assessmentQuestionResultRepository.countByQuestion_Assessment_IdAndStudentProfileIdAndScoreIsNotNull(assessmentId, studentProfileId)

    return gradedCount >= questionCount
  }

  /** The assessment, when the caller is faculty of its cohort. Throws [ForbiddenException] (403) otherwise. */
  private fun requireFaculty(assessmentId: String): Assessment {
    val (assessment, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    if (!membership.isFaculty()) {
      throw ForbiddenException("O usuário autenticado não é um docente da avaliação.")
    }

    return assessment
  }

  /**
   * The assessment, when the caller may read the grades of [studentProfileId]: faculty always, the student itself only
   * when the assessment shows the grades.
   */
  private fun requireReadableGrades(assessmentId: String, studentProfileId: String): Assessment {
    val authenticatedProfile = getAuthenticatedProfile()
    val (assessment, membership) = assessmentAccessService.findReadableAssessmentWithMembership(assessmentId)

    if (membership.isFaculty()) return assessment

    if (authenticatedProfile.profileId != studentProfileId) {
      throw ForbiddenException("O usuário autenticado não é um docente da avaliação nem o estudante da questão.")
    }

    if (assessmentParametersRepository.findByAssessmentId(assessment.id!!)?.showAssignedGrades == false) {
      throw NotFoundException("As notas desta atividade ainda não foram liberadas.")
    }

    return assessment
  }

  /**
   * Authenticated profile. Endpoints that call this method must use [io.correcta.core.security.annotations.IsLoggedUser].
   */
  fun getAuthenticatedProfile(): ProfilePrincipal = scopeEvaluator.currentProfile()
    ?: throw InternalServerErrorException("Falha ao recuperar o principal da autenticação")
}