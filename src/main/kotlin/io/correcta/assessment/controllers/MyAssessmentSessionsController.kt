package io.correcta.assessment.controllers

import io.correcta.assessment.models.request.SessionFilterRequest
import io.correcta.assessment.models.response.GetAssessmentSessionResponse
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationRequest
import io.correcta.core.security.annotations.IsLoggedUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springdoc.core.annotations.ParameterObject
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping

/** Sessions of the authenticated student across all cohorts. */
@RequestMapping("/api/v1/assessment-sessions")
@Tag(name = "My Assessment Sessions", description = "The authenticated student's sessions in every cohort.")
interface MyAssessmentSessionsController {

  /** Lists the sessions of the authenticated student. */
  @GetMapping("/me")
  @IsLoggedUser
  fun getMySessions(
    @Valid @ParameterObject filter: SessionFilterRequest,
    @Valid @ParameterObject pagination: PaginationRequest,
  ): PagedResponse<GetAssessmentSessionResponse>
}