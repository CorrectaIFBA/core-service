package io.correcta.assessment.models.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.Size
import java.math.BigDecimal

/** Body to set the score and the faculty comment of one student in one question. */
data class GradeAssessmentQuestionResultRequest(
  @field:Schema(description = "Score of the student in the question. Null clears it.", example = "8.50")
  @field:DecimalMin(value = "0.00", message = "A nota deve ser maior ou igual a 0")
  @field:Digits(integer = 3, fraction = 2, message = "A nota deve ter no máximo 3 dígitos inteiros e 2 decimais")
  val score: BigDecimal? = null,

  @field:Schema(description = "Faculty comment on the student's answer. Null clears it.")
  @field:Size(max = 65535, message = "O comentário deve ter no máximo 65535 caracteres")
  val comment: String? = null,
)