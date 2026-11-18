package io.correcta.assessment.controllers

import io.correcta.assessment.models.response.GetAssessmentQuestionResultResponse
import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.security.annotations.IsProfileType
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping

/** Scores and faculty comments of every student in every question of an assessment. */
@RequestMapping("/api/v1/assessments/{assessmentId}/results")
@Tag(name = "Assessment Results", description = "Scores and faculty comments of every student in the assessment.")
interface AssessmentResultsController {

  /** Lists the results of every student in every question. Faculty only. */
  @GetMapping
  @IsLoggedUser
  @IsProfileType("FACULTY")
  fun getAssessmentResults(@PathVariable assessmentId: String): List<GetAssessmentQuestionResultResponse>
}