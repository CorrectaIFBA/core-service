package io.correcta.cohort.models.request

import io.correcta.cohort.models.request.CreateCohortRequest.Companion.SLUG_PATTERN
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/** Name, slug and description of the cohort a clone creates. Everything else comes from the original. */
data class CloneCohortRequest(
  @field:Schema(description = "Name of the new cohort.", example = "Introdução à Ciência da Computação 2027.1")
  @field:NotBlank(message = "O nome é obrigatório")
  @field:Size(max = 255, message = "O nome deve ter no máximo 255 caracteres")
  val name: String,

  @field:Schema(description = "Human-readable unique identifier. Generated from the name when omitted.", example = "intro-ciencia-computacao-2027-1")
  @field:Size(max = 160, message = "O slug deve ter no máximo 160 caracteres")
  @field:Pattern(regexp = SLUG_PATTERN, message = "O slug deve conter apenas letras minúsculas, números e hífens")
  val slug: String? = null,

  @field:Schema(description = "Description of the new cohort. Left empty when omitted.")
  @field:Size(max = 1024, message = "A descrição deve ter no máximo 1024 caracteres")
  val description: String? = null,
)