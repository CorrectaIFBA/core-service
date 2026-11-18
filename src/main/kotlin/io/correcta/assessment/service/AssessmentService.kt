package io.correcta.assessment.service

import io.correcta.assessment.api.AssessmentView
import io.correcta.assessment.entities.Assessment
import io.correcta.assessment.entities.AssessmentParameterChangeLog
import io.correcta.assessment.entities.AssessmentParameters
import io.correcta.assessment.entities.AssessmentState
import io.correcta.assessment.models.request.AssessmentFilterRequest
import io.correcta.assessment.models.request.AssessmentParametersRequest
import io.correcta.assessment.models.request.ChangeAssessmentParametersRequest
import io.correcta.assessment.models.request.CreateAssessmentRequest
import io.correcta.assessment.models.request.UpdateAssessmentRequest
import io.correcta.assessment.models.response.GetAssessmentResponse
import io.correcta.assessment.repositories.AssessmentParameterChangeLogRepository
import io.correcta.assessment.repositories.AssessmentParametersRepository
import io.correcta.assessment.repositories.AssessmentQuestionRepository
import io.correcta.assessment.repositories.AssessmentQuestionResultRepository
import io.correcta.assessment.repositories.AssessmentRepository
import io.correcta.assessment.repositories.specifications.AssessmentSpecifications
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationExt.toPageRequest
import io.correcta.core.pagination.PaginationExt.toPagedResponse
import io.correcta.core.pagination.PaginationRequest
import io.correcta.core.utils.SlugExt.toSlug
import io.correcta.core.utils.SlugExt.uniqueSlug
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode

/** Business rules of assessments: listing, creation, edition, state changes and parameters. */
@Service
class AssessmentService(
  val assessmentRepository: AssessmentRepository,
  val assessmentParametersRepository: AssessmentParametersRepository,
  val assessmentParameterChangeLogRepository: AssessmentParameterChangeLogRepository,
  val assessmentQuestionRepository: AssessmentQuestionRepository,
  val assessmentQuestionResultRepository: AssessmentQuestionResultRepository,
  val assessmentAccessService: AssessmentAccessService,
  val assessmentSessionService: AssessmentSessionService,
) {

  /**
   * Lists the assessments of the cohort in the filter. The cohort is required; students only see published assessments.
   */
  @Transactional(readOnly = true)
  fun getMyAssessments(filter: AssessmentFilterRequest, pagination: PaginationRequest): PagedResponse<GetAssessmentResponse> {
    val pageRequest = pagination.toPageRequest(allowedSortFields = ASSESSMENT_SORT_FIELDS)

    val cohortId = filter.cohortId?.trim()?.takeIf { it.isNotEmpty() }
      ?: throw BadRequestException("A turma é obrigatória para listar atividades.")

    val membership = assessmentAccessService.requireCohortMember(cohortId)
    val assessmentsPage = assessmentRepository.findAll(buildCohortAssessmentsSpecification(cohortId, filter, membership), pageRequest)

    val assessmentIds = assessmentsPage.content.map { it.id!! }
    val parametersByAssessmentId = assessmentParametersRepository
      .findAllByAssessmentIdIn(assessmentIds)
      .associateBy { it.assessment.id!! }
    val questionSummariesByAssessmentId = findQuestionSummaries(assessmentIds)
    val scoresByAssessmentId = findCallerScores(questionSummariesByAssessmentId, parametersByAssessmentId)
    val sessionsByAssessmentId = assessmentSessionService.summarizeMySessions(assessmentIds)

    return assessmentsPage.toPagedResponse { assessment ->
      GetAssessmentResponse.fromAssessment(
        assessment,
        parametersByAssessmentId[assessment.id],
        questionSummariesByAssessmentId[assessment.id],
        scoresByAssessmentId[assessment.id],
        sessionsByAssessmentId[assessment.id],
      )
    }
  }

  /** Returns an assessment readable by the caller. */
  @Transactional(readOnly = true)
  fun getAssessment(assessmentId: String): GetAssessmentResponse {
    val assessment = assessmentAccessService.findReadableAssessment(assessmentId)

    return buildAssessmentResponse(assessment, assessmentParametersRepository.findByAssessmentId(assessmentId))
  }

  /** Returns the assessment with [slug] in [cohortId], with the same access rules as [getAssessment]. */
  @Transactional(readOnly = true)
  fun getAssessmentBySlug(cohortId: String, slug: String): GetAssessmentResponse {
    val assessment = assessmentRepository.findByCohortIdAndSlug(cohortId, slug)
      ?: throw NotFoundException("Atividade não encontrada.")

    return getAssessment(assessment.id!!)
  }

  /** Returns the cohort and owner of an assessment. No access checks: internal use only. */
  @Transactional(readOnly = true)
  fun findAssessmentView(assessmentId: String): AssessmentView? {
    val assessment = assessmentRepository.findById(assessmentId).orElse(null) ?: return null
    val parameters = assessmentParametersRepository.findByAssessmentId(assessmentId)

    return AssessmentView(
      id = assessment.id!!,
      cohortId = assessment.cohortId,
      ownerProfileId = assessment.ownerProfileId,
      state = assessment.state.name,
      studentsSeeScore = (parameters?.canViewDefinitiveTestcaseScoringAfterSubmission ?: true) &&
        !(parameters?.showTestcaseScoringOnlyAfterGrading == true && !parameters.showAssignedGrades),
      scoringWaitsForGrades = parameters?.showTestcaseScoringOnlyAfterGrading ?: false,
    )
  }

  /** Creates a draft assessment and its parameters. Without a slug, a unique slug is generated from the title. */
  @Transactional
  fun createAssessment(request: CreateAssessmentRequest): GetAssessmentResponse {
    val principal = assessmentAccessService.getAuthenticatedProfile()
    val cohortId = request.cohortId!!.trim()

    assessmentAccessService.requireActiveCohortFaculty(cohortId)

    val assessment = assessmentRepository.save(
      Assessment(
        ownerProfileId = principal.profileId,
        cohortId = cohortId,
        title = request.title.trim(),
        slug = resolveNewAssessmentSlug(cohortId, request),
        description = request.description.trimToNull(),
        dueDate = request.dueDate,
      ),
    )

    val parameters = assessmentParametersRepository.save(
      (request.parameters ?: AssessmentParametersRequest()).toAssessmentParameters(assessment),
    )

    return buildAssessmentResponse(assessment, parameters)
  }

  /** Publishes the assessment. It needs at least one question. */
  @Transactional
  fun publishAssessment(assessmentId: String): GetAssessmentResponse = changeAssessmentState(assessmentId, AssessmentState.PUBLISHED, "A atividade já está publicada.")

  /** Archives the assessment and expires its running sessions. */
  @Transactional
  fun archiveAssessment(assessmentId: String): GetAssessmentResponse = changeAssessmentState(assessmentId, AssessmentState.ARCHIVED, "A atividade já está arquivada.")

  /** Replaces the title, slug, description and due date. */
  @Transactional
  fun editAssessment(assessmentId: String, request: UpdateAssessmentRequest): GetAssessmentResponse {
    val assessment = assessmentAccessService.findManageableAssessment(assessmentId)
    val newSlug = request.slug?.takeIf { it != assessment.slug }

    if (newSlug != null) {
      assertSlugAvailable(assessment.cohortId!!, newSlug, assessmentId)
      assessment.slug = newSlug
    }

    assessment.title = request.title.trim()
    assessment.description = request.description.trimToNull()
    assessment.dueDate = request.dueDate

    return buildAssessmentResponse(
      assessmentRepository.saveAndFlush(assessment),
      assessmentParametersRepository.findByAssessmentId(assessmentId),
    )
  }

  /** Applies the change and saves one [AssessmentParameterChangeLog] per changed value. */
  @Transactional
  fun changeAssessmentParameters(assessmentId: String, request: ChangeAssessmentParametersRequest): GetAssessmentResponse {
    val principal = assessmentAccessService.getAuthenticatedProfile()
    val assessment = assessmentAccessService.findManageableAssessment(assessmentId)

    val parameters = assessmentParametersRepository.findByAssessmentId(assessmentId)
      ?: AssessmentParametersRequest().toAssessmentParameters(assessment)

    val previousValues = parameters.toParameterValues()

    request.applyChangesTo(parameters)

    val changeLogs = buildParameterChangeLogs(assessment, principal.profileId, previousValues, parameters.toParameterValues())

    if (changeLogs.isEmpty() && parameters.id != null) {
      return buildAssessmentResponse(assessment, parameters)
    }

    val savedParameters = assessmentParametersRepository.saveAndFlush(parameters)

    assessmentParameterChangeLogRepository.saveAll(changeLogs)

    return buildAssessmentResponse(assessment, savedParameters)
  }

  private fun buildCohortAssessmentsSpecification(
    cohortId: String,
    filter: AssessmentFilterRequest,
    membership: CohortMembershipView,
  ): Specification<Assessment> = Specification.allOf(
    listOfNotNull(
      AssessmentSpecifications.isOfCohort(cohortId),
      AssessmentSpecifications.titleContains(filter.title),
      AssessmentSpecifications.hasState(filter.state),
      AssessmentSpecifications.hasState(AssessmentState.PUBLISHED).takeUnless { membership.isFaculty() },
    ),
  )

  private fun changeAssessmentState(assessmentId: String, targetState: AssessmentState, alreadyInStateMessage: String): GetAssessmentResponse {
    val assessment = assessmentAccessService.findManageableAssessment(assessmentId)

    if (assessment.state == targetState) {
      throw ConflictException(alreadyInStateMessage)
    }

    if (targetState == AssessmentState.PUBLISHED && !assessmentQuestionRepository.existsByAssessmentId(assessmentId)) {
      throw ConflictException("A atividade precisa de ao menos uma questão para ser publicada.")
    }

    assessment.state = targetState

    if (targetState == AssessmentState.ARCHIVED) {
      assessmentSessionService.expireRunningSessionsOfArchivedAssessment(assessment)
    }

    return buildAssessmentResponse(
      assessmentRepository.saveAndFlush(assessment),
      assessmentParametersRepository.findByAssessmentId(assessmentId),
    )
  }

  private fun buildAssessmentResponse(assessment: Assessment, parameters: AssessmentParameters?): GetAssessmentResponse {
    val assessmentIds = listOf(assessment.id!!)
    val questionSummariesByAssessmentId = findQuestionSummaries(assessmentIds)

    return GetAssessmentResponse.fromAssessment(
      assessment,
      parameters,
      questionSummariesByAssessmentId[assessment.id],
      findCallerScores(questionSummariesByAssessmentId, listOfNotNull(parameters).associateBy { assessment.id!! })[assessment.id],
      assessmentSessionService.summarizeMySessions(assessmentIds)[assessment.id],
    )
  }

  private fun findQuestionSummaries(assessmentIds: List<String>): Map<String, AssessmentQuestionRepository.QuestionSummary> {
    if (assessmentIds.isEmpty()) return emptyMap()

    return assessmentQuestionRepository.summarizeByAssessmentIds(assessmentIds).associateBy { it.assessmentId }
  }

  /**
   * Final score of the caller in each assessment of [questionSummariesByAssessmentId]: the mean of the grades of its
   * questions, rounded to 2 decimals, a question without a grade counting as zero. Assessments where the caller has no grade, or whose
   * parameters in [parametersByAssessmentId] hide the grades, are absent.
   */
  private fun findCallerScores(
    questionSummariesByAssessmentId: Map<String, AssessmentQuestionRepository.QuestionSummary>,
    parametersByAssessmentId: Map<String, AssessmentParameters>,
  ): Map<String, BigDecimal> {
    val visibleAssessmentIds = questionSummariesByAssessmentId.keys
      .filter { parametersByAssessmentId[it]?.showAssignedGrades ?: true }

    if (visibleAssessmentIds.isEmpty()) return emptyMap()

    val profileId = assessmentAccessService.getAuthenticatedProfile().profileId

    return assessmentQuestionResultRepository
      .findAllByQuestion_Assessment_IdInAndStudentProfileId(visibleAssessmentIds, profileId)
      .filter { it.score != null }
      .groupBy { it.question.assessment.id!! }
      .mapNotNull { (assessmentId, results) ->
        val questionCount = questionSummariesByAssessmentId[assessmentId]?.questionCount ?: return@mapNotNull null
        val totalScore = results.sumOf { it.score!! }

        assessmentId to totalScore.divide(BigDecimal(questionCount), 2, RoundingMode.HALF_UP)
      }
      .toMap()
  }

  /** The requested slug, checked to be free, or a unique slug generated from the title. */
  private fun resolveNewAssessmentSlug(cohortId: String, request: CreateAssessmentRequest): String {
    val requestedSlug = request.slug

    if (requestedSlug != null) {
      assertSlugAvailable(cohortId, requestedSlug, assessmentId = null)

      return requestedSlug
    }

    return uniqueSlug(request.title.toSlug(FALLBACK_SLUG)) { assessmentRepository.existsByCohortIdAndSlug(cohortId, it) }
  }

  /** Throws [ConflictException] (409) when another assessment of the cohort than [assessmentId] uses [slug]. */
  private fun assertSlugAvailable(cohortId: String, slug: String, assessmentId: String?) {
    val taken = if (assessmentId == null) {
      assessmentRepository.existsByCohortIdAndSlug(cohortId, slug)
    } else {
      assessmentRepository.existsByCohortIdAndSlugAndIdNot(cohortId, slug, assessmentId)
    }

    if (taken) {
      throw ConflictException("Já existe uma atividade com o slug '$slug' nesta turma.")
    }
  }

  private fun buildParameterChangeLogs(
    assessment: Assessment,
    changerProfileId: String,
    previousValues: Map<String, Any?>,
    currentValues: Map<String, Any?>,
  ): List<AssessmentParameterChangeLog> = currentValues
    .filter { (name, value) -> previousValues[name] != value }
    .map { (name, value) ->
      AssessmentParameterChangeLog(
        assessment = assessment,
        changerProfileId = changerProfileId,
        parameterName = name,
        oldValue = previousValues[name].toString(),
        newValue = value.toString(),
      )
    }

  private fun String?.trimToNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

  private fun AssessmentParameters.toParameterValues(): Map<String, Any?> = mapOf(
    "canBeSubmittedAfterDueDate" to canBeSubmittedAfterDueDate,
    "maximumTimeAllowed" to maximumTimeAllowed,
    "showCompilationErrors" to showCompilationErrors,
    "canViewDefinitiveTestcaseScoringAfterSubmission" to canViewDefinitiveTestcaseScoringAfterSubmission,
    "showTestcaseScoringOnlyAfterGrading" to showTestcaseScoringOnlyAfterGrading,
    "showAssignedGrades" to showAssignedGrades,
  )

  companion object {
    private val ASSESSMENT_SORT_FIELDS = setOf("createdAt", "title", "dueDate")
    private const val FALLBACK_SLUG = "atividade"
  }
}