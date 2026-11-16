package io.correcta.evaluation.controllers

import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationRequest
import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.web.error.ErrorResponse
import io.correcta.core.web.error.ValidationErrorResponse
import io.correcta.evaluation.models.response.GetEvaluationResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springdoc.core.annotations.ParameterObject
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus

@RequestMapping("/evaluations")
@Tag(name = "Evaluations", description = "Evaluations orchestrated by this service.")
interface EvaluationsController {

  @Operation(
    summary = "List evaluations",
    description = "Returns a page of evaluations.",
    security = [SecurityRequirement(name = "bearerAuth")],
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Evaluations successfully retrieved."),
      ApiResponse(
        responseCode = "400",
        description = "Invalid pagination parameters.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ValidationErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  @GetMapping
  @IsLoggedUser
  fun getEvaluations(@Valid @ParameterObject pagination: PaginationRequest): PagedResponse<GetEvaluationResponse>

  @Operation(
    summary = "Get evaluation",
    description = "Returns one evaluation.",
    security = [SecurityRequirement(name = "bearerAuth")],
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Evaluation successfully retrieved."),
      ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Evaluation not found.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  @GetMapping("/{evaluationId}")
  @IsLoggedUser
  fun getEvaluation(@PathVariable evaluationId: String): GetEvaluationResponse

  @Operation(
    summary = "Create evaluation",
    description = "Creates an evaluation.",
    security = [SecurityRequirement(name = "bearerAuth")],
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "201", description = "Evaluation successfully created."),
      ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @IsLoggedUser
  fun createEvaluation(): GetEvaluationResponse
}