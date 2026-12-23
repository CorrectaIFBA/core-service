package io.correcta.assessment.service

import io.correcta.assessment.entities.AssessmentQuestionTestcase
import io.correcta.assessment.entities.AssessmentQuestionTestcaseType
import io.correcta.assessment.models.request.BulkUpdateAssessmentQuestionTestcaseRequest
import io.correcta.assessment.models.request.CreateAssessmentQuestionTestcaseRequest
import io.correcta.assessment.models.request.ImportAssessmentQuestionTestcasesRequest
import io.correcta.assessment.models.request.UpdateAssessmentQuestionTestcaseRequest
import io.correcta.assessment.models.response.GetAssessmentQuestionTestcaseResponse
import io.correcta.assessment.repositories.AssessmentQuestionTestcaseRepository
import io.correcta.assessment.repositories.AssessmentSessionRepository
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ConflictException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile

/** Business rules of the test cases of a question. */
@Service
class AssessmentQuestionTestcaseService(
  val assessmentQuestionTestcaseRepository: AssessmentQuestionTestcaseRepository,
  val assessmentAccessService: AssessmentAccessService,
  val assessmentSessionRepository: AssessmentSessionRepository,
  val assessmentQuestionReader: AssessmentQuestionReader,
  val questionChangeAnnouncer: QuestionChangeAnnouncer,
) {

  /** Lists the test cases visible to the caller, ordered by position. Students only see list-visible types. */
  @Transactional(readOnly = true)
  fun getTestcases(assessmentId: String, questionId: String): List<GetAssessmentQuestionTestcaseResponse> {
    val assessment = assessmentAccessService.findAssessmentWithVisibleQuestions(assessmentId)
    val isFaculty = assessmentAccessService.requireCohortMember(assessment.cohortId!!).isFaculty()

    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    return assessmentQuestionTestcaseRepository
      .findByQuestionIdOrderByPositionAsc(questionId)
      .filter { isFaculty || it.type.isListVisible }
      .map { GetAssessmentQuestionTestcaseResponse.fromTestcase(it, isFaculty) }
  }

  /** Creates a test case at the given free position, or after the last one. */
  @Transactional
  fun createTestcase(
    assessmentId: String,
    questionId: String,
    request: CreateAssessmentQuestionTestcaseRequest,
  ): GetAssessmentQuestionTestcaseResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)

    val question = assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)
    val requestedPosition = request.position

    if (requestedPosition != null) {
      assertPositionAvailable(questionId, requestedPosition)
    }

    val testcase = assessmentQuestionTestcaseRepository.save(
      AssessmentQuestionTestcase(
        question = question,
        position = requestedPosition ?: findNextTestcasePosition(questionId),
        input = request.input,
        expectedOutput = request.expectedOutput,
        timeLimitSeconds = request.timeLimitSeconds,
        memoryLimitMB = request.memoryLimitMB,
        type = request.type!!,
      ),
    )

    return GetAssessmentQuestionTestcaseResponse.fromTestcase(testcase, isFaculty = true)
  }

  /** Replaces the fields of a test case. The new position must be free. A change to what runs is run again on the submissions. */
  @Transactional
  fun updateTestcase(
    assessmentId: String,
    questionId: String,
    testcaseId: String,
    request: UpdateAssessmentQuestionTestcaseRequest,
  ): GetAssessmentQuestionTestcaseResponse {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    val testcase = assessmentQuestionReader.getTestcaseOfQuestion(questionId, testcaseId)
    val previousRun = testcase.runFields()
    val newPosition = request.position?.takeIf { it != testcase.position }

    if (newPosition != null) {
      assertPositionAvailable(questionId, newPosition)
      testcase.position = newPosition
    }

    testcase.input = request.input
    request.expectedOutput?.let { testcase.expectedOutput = it }
    testcase.timeLimitSeconds = request.timeLimitSeconds
    testcase.memoryLimitMB = request.memoryLimitMB
    request.type?.let { testcase.type = it }

    val updatedTestcase = assessmentQuestionTestcaseRepository.save(testcase)

    if (updatedTestcase.runFields() != previousRun) questionChangeAnnouncer.testcasesEdited(assessmentId, questionId, listOf(testcaseId))

    return GetAssessmentQuestionTestcaseResponse.fromTestcase(updatedTestcase, isFaculty = true)
  }

  /** Applies the non-null fields of the request to every listed test case. The ones that changed run again on the submissions. */
  @Transactional
  fun bulkUpdateTestcases(
    assessmentId: String,
    questionId: String,
    request: BulkUpdateAssessmentQuestionTestcaseRequest,
  ): List<GetAssessmentQuestionTestcaseResponse> {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    val testcases = assessmentQuestionReader.getTestcasesOfQuestion(questionId, request.testCaseIds)

    val previousRunsById = testcases.associate { it.id!! to it.runFields() }

    val updatedTestcases = testcases.map { testcase ->
      request.timeLimitSeconds?.let { testcase.timeLimitSeconds = it }
      request.memoryLimitMB?.let { testcase.memoryLimitMB = it }
      request.type?.let { testcase.type = it }

      assessmentQuestionTestcaseRepository.save(testcase)
    }

    val editedIds = updatedTestcases.filter { it.runFields() != previousRunsById[it.id!!] }.map { it.id!! }

    questionChangeAnnouncer.testcasesEdited(assessmentId, questionId, editedIds)

    return updatedTestcases.map { GetAssessmentQuestionTestcaseResponse.fromTestcase(it, isFaculty = true) }
  }

  /** Deletes a test case and its results. After a student starts, only `PUBLIC` test cases can be deleted. */
  @Transactional
  fun deleteTestcase(assessmentId: String, questionId: String, testcaseId: String) {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    val testcase = assessmentQuestionReader.getTestcaseOfQuestion(questionId, testcaseId)

    assertTestcasesCanBeDeleted(assessmentId, listOf(testcase))

    assessmentQuestionTestcaseRepository.delete(testcase)
    questionChangeAnnouncer.testcasesDeleted(assessmentId, questionId, listOf(testcaseId))
  }

  /** Deletes the listed test cases, with the same rule as [deleteTestcase]. */
  @Transactional
  fun bulkDeleteTestcases(assessmentId: String, questionId: String, testcaseIds: List<String>) {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    if (testcaseIds.isEmpty()) {
      throw BadRequestException("Selecione ao menos um caso de teste.")
    }

    val testcases = assessmentQuestionReader.getTestcasesOfQuestion(questionId, testcaseIds)

    assertTestcasesCanBeDeleted(assessmentId, testcases)

    assessmentQuestionTestcaseRepository.deleteAll(testcases)
    questionChangeAnnouncer.testcasesDeleted(assessmentId, questionId, testcaseIds)
  }

  /** Creates one test case per pair of lines of [inputs] and [outputs]. Both files must have the same number of lines. */
  @Transactional
  fun importTestcases(
    assessmentId: String,
    questionId: String,
    request: ImportAssessmentQuestionTestcasesRequest,
    inputs: MultipartFile,
    outputs: MultipartFile,
  ): List<GetAssessmentQuestionTestcaseResponse> {
    assessmentAccessService.findManageableAssessment(assessmentId)

    val question = assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)
    val inputLines = inputs.inputStream.reader().readLines()
    val outputLines = outputs.inputStream.reader().readLines()

    if (inputLines.size != outputLines.size) {
      throw BadRequestException("O número de linhas de entrada e saída não corresponde.")
    }

    val firstPosition = findNextTestcasePosition(questionId)

    val testcases = inputLines.zip(outputLines).mapIndexed { index, (input, output) ->
      AssessmentQuestionTestcase(
        question = question,
        position = firstPosition + index,
        input = input,
        expectedOutput = output,
        timeLimitSeconds = request.timeLimitSeconds,
        memoryLimitMB = request.memoryLimitMB,
        type = request.type!!,
      )
    }

    return assessmentQuestionTestcaseRepository
      .saveAll(testcases)
      .map { GetAssessmentQuestionTestcaseResponse.fromTestcase(it, isFaculty = true) }
  }

  /**
   * Renumbers every test case of the question, from 1, in the order of [newOrder].
   *
   * Positions go through negative values first, so the unique position constraint never fails.
   */
  @Transactional
  fun reorderTestcases(assessmentId: String, questionId: String, newOrder: List<String>): List<GetAssessmentQuestionTestcaseResponse> {
    assessmentAccessService.findManageableAssessment(assessmentId)
    assessmentQuestionReader.getQuestionOfAssessment(assessmentId, questionId)

    val testcases = assessmentQuestionTestcaseRepository.findByQuestionIdOrderByPositionAsc(questionId)

    if (newOrder.size != testcases.size || !newOrder.containsAll(testcases.map { it.id!! })) {
      throw BadRequestException("A nova ordem de casos de teste não corresponde aos casos de teste existentes.")
    }

    val testcasesById = testcases.associateBy { it.id!! }
    val reorderedTestcases = newOrder.map { testcaseId -> testcasesById.getValue(testcaseId) }

    reorderedTestcases.forEachIndexed { index, testcase -> testcase.position = -(index + 1) }
    assessmentQuestionTestcaseRepository.saveAllAndFlush(reorderedTestcases)

    reorderedTestcases.forEachIndexed { index, testcase -> testcase.position = index + 1 }

    return assessmentQuestionTestcaseRepository
      .saveAll(reorderedTestcases)
      .map { GetAssessmentQuestionTestcaseResponse.fromTestcase(it, isFaculty = true) }
  }

  /** The fields a submission's result depends on; the position is not one of them. */
  private fun AssessmentQuestionTestcase.runFields(): List<Any> = listOf(input, expectedOutput, timeLimitSeconds, memoryLimitMB, type)

  private fun findNextTestcasePosition(questionId: String): Int = (assessmentQuestionTestcaseRepository.findMaxPositionByQuestionId(questionId) ?: 0) + 1

  /** Throws [ConflictException] (409) when a test case of the question is at [position]. */
  private fun assertPositionAvailable(questionId: String, position: Int) {
    if (assessmentQuestionTestcaseRepository.findByQuestionIdAndPosition(questionId, position) != null) {
      throw ConflictException("Já existe um caso de teste na posição $position.")
    }
  }

  /** Throws [ConflictException] (409) when a student started and any of [testcases] is not `PUBLIC`. */
  private fun assertTestcasesCanBeDeleted(assessmentId: String, testcases: List<AssessmentQuestionTestcase>) {
    val removesGradingTestcase = testcases.any { it.type != AssessmentQuestionTestcaseType.PUBLIC }

    if (removesGradingTestcase && assessmentSessionRepository.existsByAssessmentId(assessmentId)) {
      throw ConflictException("Estudantes já iniciaram a atividade: casos de teste privados e de avaliação não podem ser excluídos.")
    }
  }
}