package io.correcta.evaluation.controllers

import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.security.annotations.IsProfileType
import io.correcta.core.web.error.ErrorResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus

@RequestMapping("/previews")
@Tag(name = "Previews", description = "Runs of the student's code against the visible test cases.")
interface PreviewsController {

  @Operation(
    summary = "Cancel a preview",
    description = "Asks the runner to stop the preview. The result arrives on the preview WebSocket as CANCELLED. " +
      "A preview that already ended is left as is.",
    security = [SecurityRequirement(name = "bearerAuth")],
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "202", description = "Cancellation requested."),
      ApiResponse(
        responseCode = "401",
        description = "Authentication is required.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "No preview with this id belongs to the caller.",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  @PostMapping("/{executionId}/cancel")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @IsLoggedUser
  @IsProfileType("STUDENT")
  fun cancelPreview(@PathVariable executionId: String)
}