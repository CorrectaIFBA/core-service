package io.correcta.assessment.controllers

import io.correcta.assessment.models.request.BulkUpdateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.request.CreateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.request.UpdateAssessmentQuestionCriterionRequest
import io.correcta.assessment.models.response.GetAssessmentQuestionCriterionResponse
import io.correcta.core.security.annotations.IsLoggedUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

/** Criteria of a question. Only faculty of the cohort see and manage them. */
@RequestMapping("/api/v1/assessments/{assessmentId}/questions/{questionId}/criteria")
@Tag(name = "Assessment Question Criteria", description = "Requirements the LLM evaluation checks a question's answers against.")
interface AssessmentQuestionCriteriaController {

  /** Lists the criteria of the question, ordered by creation date. Faculty only. */
  @GetMapping
  @IsLoggedUser
  fun getCriteria(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
  ): List<GetAssessmentQuestionCriterionResponse>

  /** Creates a criterion. Faculty only. */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @IsLoggedUser
  fun createCriterion(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
    @Valid @RequestBody body: CreateAssessmentQuestionCriterionRequest,
  ): GetAssessmentQuestionCriterionResponse

  /** Replaces the fields of one criterion. Faculty only. */
  @PostMapping("/{criterionId}/edit")
  @IsLoggedUser
  fun editCriterion(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
    @PathVariable criterionId: String,
    @Valid @RequestBody body: UpdateAssessmentQuestionCriterionRequest,
  ): GetAssessmentQuestionCriterionResponse

  /** Sets the weight of several criteria at once, each to its own value. Faculty only. */
  @PostMapping("/bulk-edit")
  @IsLoggedUser
  fun bulkEditCriteria(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
    @Valid @RequestBody body: BulkUpdateAssessmentQuestionCriterionRequest,
  ): List<GetAssessmentQuestionCriterionResponse>

  /** Deletes one criterion. Faculty only. */
  @DeleteMapping("/{criterionId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @IsLoggedUser
  fun deleteCriterion(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
    @PathVariable criterionId: String,
  )

  /** Deletes the criteria with the IDs in the body. Faculty only. */
  @PostMapping("/bulk-delete")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @IsLoggedUser
  fun bulkDeleteCriteria(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
    @RequestBody body: List<String>,
  )
}