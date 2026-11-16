package io.correcta.evaluation.controllers

import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.security.annotations.IsProfileType
import io.correcta.core.web.error.ErrorResponse
import io.correcta.evaluation.models.response.GetResultSummaryResponse
import io.correcta.evaluation.models.response.GetSubmissionResultResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam

@RequestMapping("/evaluations")
@Tag(name = "Submission results", description = "Final evaluations of the submitted questions.")
interface SubmissionResultsController {

  @Operation(
    summary = "List the results of a student's submissions",
    description = "One result per submitted question. Students see their own percentages; the cohort's faculty also see " +
      "the compilation outcome and every test case result. Without profileId, returns the caller's own results.",
    security = [SecurityRequirement(name = "bearerAuth")],
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Results successfully retrieved."),
      ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Assessment not found, or the caller cannot see these results.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  @GetMapping("/assessment/{assessmentId}/results")
  @IsLoggedUser
  @IsProfileType("STUDENT", "FACULTY")
  fun getSubmissionResults(
    @PathVariable assessmentId: String,
    @RequestParam(name = "profileId", required = false) profileId: String?,
  ): List<GetSubmissionResultResponse>

  @Operation(
    summary = "Summarize the result of a student's attempt",
    description = "Mean of the percentages of every question of the assessment; a question without a final evaluation " +
      "counts as 0. Students see their own status and percentage; the cohort's faculty also see each question. " +
      "Without profileId, returns the caller's own result.",
    security = [SecurityRequirement(name = "bearerAuth")],
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Result successfully retrieved."),
      ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Assessment not found, or the caller cannot see these results.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  @GetMapping("/assessment/{assessmentId}/results/summary")
  @IsLoggedUser
  @IsProfileType("STUDENT", "FACULTY")
  fun getResultSummary(
    @PathVariable assessmentId: String,
    @RequestParam(name = "profileId", required = false) profileId: String?,
  ): GetResultSummaryResponse

  @Operation(
    summary = "Summarize the results of every student",
    description = "Faculty only. One summary per student with a final evaluation in the assessment, with each question.",
    security = [SecurityRequirement(name = "bearerAuth")],
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Results successfully retrieved."),
      ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Assessment not found, or the caller cannot see these results.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  @GetMapping("/assessment/{assessmentId}/results/students")
  @IsLoggedUser
  @IsProfileType("FACULTY")
  fun getStudentResultSummaries(@PathVariable assessmentId: String): List<GetResultSummaryResponse>
}