package io.correcta.assessment.controllers

import io.correcta.assessment.models.request.GradeAssessmentQuestionResultRequest
import io.correcta.assessment.models.response.GetAssessmentQuestionResultLogResponse
import io.correcta.assessment.models.response.GetAssessmentQuestionResultResponse
import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.security.annotations.IsProfileType
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.*

/** Scores and faculty comments of a question. Faculty of the cohort grade them; students see their own. */
@RequestMapping("/api/v1/assessments/{assessmentId}/questions/{questionId}/results")
@Tag(name = "Assessment Question Results", description = "Scores and faculty comments of the students in a question.")
interface AssessmentQuestionResultsController {

  /** Lists the results of every student in the question. Faculty only. */
  @GetMapping
  @IsLoggedUser
  @IsProfileType("FACULTY")
  fun getResults(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
  ): List<GetAssessmentQuestionResultResponse>

  /** Returns the result of one student in the question. Faculty, or the student itself when the assessment shows the grades. */
  @GetMapping("/students/{studentProfileId}")
  @IsLoggedUser
  @IsProfileType("FACULTY", "STUDENT")
  fun getResult(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
    @PathVariable studentProfileId: String,
  ): GetAssessmentQuestionResultResponse

  /** Sets the score and comment of one student in the question, creating the result on the first grade. Faculty only. */
  @PostMapping("/students/{studentProfileId}/grade")
  @IsLoggedUser
  @IsProfileType("FACULTY")
  fun gradeResult(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
    @PathVariable studentProfileId: String,
    @Valid @RequestBody body: GradeAssessmentQuestionResultRequest,
  ): GetAssessmentQuestionResultResponse

  /** Lists the change history of the result of one student in the question. Faculty only. */
  @GetMapping("/students/{studentProfileId}/logs")
  @IsLoggedUser
  @IsProfileType("FACULTY")
  fun getResultLogs(
    @PathVariable assessmentId: String,
    @PathVariable questionId: String,
    @PathVariable studentProfileId: String,
  ): List<GetAssessmentQuestionResultLogResponse>
}