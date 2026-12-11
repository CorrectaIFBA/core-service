package io.correcta.assessment.service

import io.correcta.assessment.api.AssessmentCriterionView
import io.correcta.assessment.api.AssessmentQuestionSummaryView
import io.correcta.assessment.api.AssessmentQuestionView
import io.correcta.assessment.api.AssessmentTestcaseView
import io.correcta.assessment.entities.AssessmentQuestion
import io.correcta.assessment.entities.AssessmentQuestionCriterion
import io.correcta.assessment.entities.AssessmentQuestionTestcase
import io.correcta.assessment.entities.AssessmentQuestionTestcaseType
import io.correcta.assessment.entities.AssessmentState
import io.correcta.assessment.entities.CodeDraft
import io.correcta.assessment.entities.ProgrammingLanguage
import io.correcta.assessment.models.request.CodeDraftRequest
import io.correcta.assessment.models.request.CreateAssessmentQuestionRequest
import io.correcta.assessment.models.request.UpdateAssessmentQuestionRequest
import io.correcta.assessment.models.response.GetAssessmentQuestionResponse
import io.correcta.assessment.models.response.GetAssessmentQuestionResultLogResponse
import io.correcta.assessment.repositories.AssessmentQuestionCriterionRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultLogRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultRepository
import io.correcta.assessment.repositories.AssessmentQuestionTestcaseRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.utils.SlugExt.toSlug
import io.correcta.core.utils.SlugExt.uniqueSlug
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode

/** Business rules of the questions of an assessment. */
@Service
class AssessmentQuestionService(
  val assessmentQuestionRepository: AssessmentQuestionRepository,
  val assessmentAccessService: AssessmentAccessService,
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentQuestionTestcaseRepository: AssessmentQuestionTestcaseRepository,
  val assessmentQuestionReader: AssessmentQuestionReader,
  val assessmentQuestionResultRepository: AssessmentQuestionResultRepository,
  val assessmentQuestionResultLogRepository: AssessmentQuestionResultLogRepository,
  val assessmentQuestionCriterionRepository: AssessmentQuestionCriterionRepository,
) {

  /** Lists the questions visible to the caller, ordered by position. */
  @Transactional(readOnly = true)
  fun getQuestions(assessmentId: String): List<GetAssessmentQuestionResponse> {
    val isFaculty = isCallerFacultyOfAssessmentWithVisibleQuestions(assessmentId)

    return assessmentQuestionRepository
      .findByAssessmentIdOrderByPositionAsc(assessmentId)
      .map { GetAssessmentQuestionResponse.fromQuestion(it, isFaculty) }
  }

  /** Returns one question visible to the caller. */
  @Transactional(readOnly = true)
  fun getQuestion(assessmentId: String, questionId: String): GetAssessmentQuestionResponse {
    val isFaculty = isCallerFacultyOfAssessmentWithVisibleQuestions(assessmentId)
    val question = assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    return GetAssessmentQuestionResponse.fromQuestion(question, isFaculty)
  }

  /** Lists the questions of an assessment, ordered by position. No access checks: internal use only. */
  @Transactional(readOnly = true)
  fun getQuestionSummaryViews(assessmentId: String): List<AssessmentQuestionSummaryView> = assessmentQuestionRepository
    .findByAssessmentIdOrderByPositionAsc(assessmentId)
    .map { AssessmentQuestionSummaryView(id = it.id!!, position = it.position, title = it.title) }

  /**
   * Returns the harness for [language], the test cases of [types] (all types when empty) and the criteria.
   * No access checks: internal use only. Criteria are faculty-only data.
   */
  @Transactional(readOnly = true)
  fun getQuestionView(
    assessmentId: String,
    questionId: String,
    language: ProgrammingLanguage,
    types: Collection<AssessmentQuestionTestcaseType>?,
  ): AssessmentQuestionView {
    val question = assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)
    val codeDraft = question.codeDrafts.find { it.language == language }
      ?: throw NotFoundException("A questão não aceita a linguagem $language.")

    return AssessmentQuestionView(
      id = question.id!!,
      assessmentId = assessmentId,
      statement = question.statement,
      language = codeDraft.language.name,
      harness = codeDraft.harness,
      testcases = findTestcasesOfTypes(questionId, types).map(::toTestcaseView),
      criteria = assessmentQuestionCriterionRepository.findByQuestionIdOrderByCreatedAtAsc(questionId).map(::toCriterionView),
    )
  }

  /**
   * Creates a question at the given position, or after the last one. Without a slug, a unique slug is generated from the title.
   */
  @Transactional
  fun createQuestion(assessmentId: String, request: CreateAssessmentQuestionRequest): GetAssessmentQuestionResponse {
    val assessment = assessmentAccessService.findManageableAssessment(assessmentId)
    val position = request.position ?: findNextQuestionPosition(assessmentId)

    assertPositionAvailable(assessmentId, position, questionId = null)

    val question = assessmentQuestionRepository.save(
      AssessmentQuestion(
        assessment = assessment,
        position = position,
        title = request.title.trim(),
        slug = resolveNewQuestionSlug(assessmentId, request),
        statement = request.statement.trim(),
        codeDrafts = buildCodeDrafts(request.codeDrafts),
        maximumGrade = request.maximumGrade!!,
        allowCopyPasting = request.allowCopyPasting,
      ),
    )

    return GetAssessmentQuestionResponse.fromQuestion(question, isFaculty = true)
  }

  /**
   * Replaces the fields of a question. A new maximum grade rescales the scores already given in the question by the
   * same ratio, so each student keeps the same share of it; each rescaled score is logged.
   */
  @Transactional
  fun updateQuestion(assessmentId: String, questionId: String, request: UpdateAssessmentQuestionRequest): GetAssessmentQuestionResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)

    val question = assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)
    val position = request.position!!
    val maximumGrade = request.maximumGrade!!

    assertPositionAvailable(assessmentId, position, questionId)

    if (maximumGrade.compareTo(question.maximumGrade) != 0) {
      rescaleScores(question, question.maximumGrade, maximumGrade)
    }

    val newSlug = request.slug?.takeIf { it != question.slug }

    if (newSlug != null) {
      assertSlugAvailable(assessmentId, newSlug, questionId)
      question.slug = newSlug
    }

    question.position = position
    question.title = request.title.trim()
    question.statement = request.statement.trim()
    question.codeDrafts.clear()
    question.codeDrafts.addAll(buildCodeDrafts(request.codeDrafts))
    question.maximumGrade = maximumGrade
    question.allowCopyPasting = request.allowCopyPasting

    return GetAssessmentQuestionResponse.fromQuestion(assessmentQuestionRepository.saveAndFlush(question), isFaculty = true)
  }

  /** Deletes a question before any student starts. A published assessment keeps at least one question. */
  @Transactional
  fun deleteQuestion(assessmentId: String, questionId: String) {
    val assessment = assessmentAccessService.findManageableAssessment(assessmentId)
    val question = assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    if (assessmentSessionRepository.existsByAssessmentId(assessmentId)) {
      throw ConflictException("Estudantes já iniciaram a atividade: a questão não pode ser excluída.")
    }

    if (assessment.state == AssessmentState.PUBLISHED && assessmentQuestionRepository.countByAssessmentId(assessmentId) <= 1) {
      throw ConflictException("Uma atividade publicada precisa de ao menos uma questão.")
    }

    assessmentQuestionRepository.delete(question)
  }

  /**
   * Multiplies every score of [question] by `newMaximum / oldMaximum`, two decimals, half up. With an old maximum of 0
   * every score is already 0 and stays so.
   */
  private fun rescaleScores(question: AssessmentQuestion, oldMaximum: BigDecimal, newMaximum: BigDecimal) {
    if (oldMaximum.signum() == 0) return

    val actorProfileId = assessmentAccessService.getAuthenticatedProfile().profileId
    val gradedResults = assessmentQuestionResultRepository.findAllByQuestionId(question.id!!).filter { it.score != null }

    gradedResults.forEach { result ->
      val rescaled = result.score!!.multiply(newMaximum).divide(oldMaximum, 2, RoundingMode.HALF_UP).min(newMaximum)

      if (rescaled.compareTo(result.score) != 0) {
        result.score = rescaled

        val updatedResult = assessmentQuestionResultRepository.save(result)

        assessmentQuestionResultLogRepository.save(GetAssessmentQuestionResultLogResponse.toLogEntry(updatedResult, actorProfileId))
      }
    }
  }

  /** Checks that the caller may see the questions of the assessment and tells whether the caller is faculty. */
  private fun isCallerFacultyOfAssessmentWithVisibleQuestions(assessmentId: String): Boolean {
    val assessment = assessmentAccessService.findAssessmentWithVisibleQuestions(assessmentId)

    return assessmentAccessService.requireCohortMember(assessment.cohortId!!).isFaculty()
  }

  private fun findTestcasesOfTypes(questionId: String, types: Collection<AssessmentQuestionTestcaseType>?): List<AssessmentQuestionTestcase> {
    if (types.isNullOrEmpty()) {
      return assessmentQuestionTestcaseRepository.findByQuestionIdOrderByPositionAsc(questionId)
    }

    return assessmentQuestionTestcaseRepository.findByQuestionIdAndTypeInOrderByPositionAsc(questionId, types)
  }

  private fun toTestcaseView(testcase: AssessmentQuestionTestcase): AssessmentTestcaseView = AssessmentTestcaseView(
    id = testcase.id!!,
    questionId = testcase.question.id!!,
    position = testcase.position,
    input = testcase.input,
    expectedOutput = testcase.expectedOutput,
    timeLimitSeconds = testcase.timeLimitSeconds,
    memoryLimitMB = testcase.memoryLimitMB,
    type = testcase.type.name,
    createdAt = testcase.createdAt!!.toString(),
    updatedAt = testcase.updatedAt!!.toString(),
  )

  private fun toCriterionView(criterion: AssessmentQuestionCriterion): AssessmentCriterionView = AssessmentCriterionView(
    id = criterion.id!!,
    questionId = criterion.question.id!!,
    title = criterion.title,
    description = criterion.description,
    weight = criterion.weight,
    createdAt = criterion.createdAt!!.toString(),
    updatedAt = criterion.updatedAt!!.toString(),
  )

  /** Throws [BadRequestException] (400) when two code drafts use the same language. */
  private fun buildCodeDrafts(requests: List<CodeDraftRequest>): MutableList<CodeDraft> {
    val codeDrafts = requests.map(CodeDraftRequest::toCodeDraft)

    if (codeDrafts.map { it.language }.toSet().size != codeDrafts.size) {
      throw BadRequestException("Cada linguagem pode ter apenas um código inicial.")
    }

    return codeDrafts.toMutableList()
  }

  private fun findNextQuestionPosition(assessmentId: String): Int = assessmentQuestionRepository.findTopByAssessmentIdOrderByPositionDesc(assessmentId)
    ?.position?.plus(1)
    ?: 0

  /** Throws [ConflictException] (409) when another question than [questionId] is at [position]. */
  private fun assertPositionAvailable(assessmentId: String, position: Int, questionId: String?) {
    val questionAtPosition = assessmentQuestionRepository.findByAssessmentIdAndPosition(assessmentId, position)

    if (questionAtPosition != null && questionAtPosition.id != questionId) {
      throw ConflictException("Já existe uma questão na posição $position.")
    }
  }

  /** The requested slug, checked to be free, or a unique slug generated from the title. */
  private fun resolveNewQuestionSlug(assessmentId: String, request: CreateAssessmentQuestionRequest): String {
    val requestedSlug = request.slug

    if (requestedSlug != null) {
      assertSlugAvailable(assessmentId, requestedSlug, questionId = null)

      return requestedSlug
    }

    return uniqueSlug(request.title.toSlug(FALLBACK_SLUG)) {
      it in RESERVED_SLUGS || assessmentQuestionRepository.existsByAssessmentIdAndSlug(assessmentId, it)
    }
  }

  /** Throws [BadRequestException] (400) for a reserved slug and [ConflictException] (409) for a slug in use. */
  private fun assertSlugAvailable(assessmentId: String, slug: String, questionId: String?) {
    if (slug in RESERVED_SLUGS) {
      throw BadRequestException("O slug '$slug' é reservado.")
    }

    val taken = if (questionId == null) {
      assessmentQuestionRepository.existsByAssessmentIdAndSlug(assessmentId, slug)
    } else {
      assessmentQuestionRepository.existsByAssessmentIdAndSlugAndIdNot(assessmentId, slug, questionId)
    }

    if (taken) {
      throw ConflictException("Já existe uma questão com o slug '$slug' nesta atividade.")
    }
  }

  companion object {
    private const val FALLBACK_SLUG = "questao"

    private val RESERVED_SLUGS = setOf("new")
  }
}