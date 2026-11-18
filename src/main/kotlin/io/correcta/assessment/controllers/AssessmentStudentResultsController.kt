package io.correcta.assessment.controllers

import io.correcta.assessment.models.response.GetAssessmentQuestionResultLogResponse
import io.correcta.assessment.models.response.GetAssessmentQuestionResultResponse
import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.security.annotations.IsProfileType
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping

/** Scores and faculty comments of one student, over every question of an assessment. */
@RequestMapping("/api/v1/assessments/{assessmentId}/students/{studentProfileId}/results")
@Tag(name = "Assessment Student Results", description = "Scores and faculty comments of one student in every question.")
interface AssessmentStudentResultsController {

  /** Lists the graded questions of the student, by position. Faculty, or the student itself when the assessment shows the grades. */
  @GetMapping
  @IsLoggedUser
  @IsProfileType("FACULTY", "STUDENT")
  fun getStudentResults(
    @PathVariable assessmentId: String,
    @PathVariable studentProfileId: String,
  ): List<GetAssessmentQuestionResultResponse>

  /** Lists every change of the student's grades, in every question, newest first. Faculty only. */
  @GetMapping("/logs")
  @IsLoggedUser
  @IsProfileType("FACULTY")
  fun getStudentResultLogs(
    @PathVariable assessmentId: String,
    @PathVariable studentProfileId: String,
  ): List<GetAssessmentQuestionResultLogResponse>
}