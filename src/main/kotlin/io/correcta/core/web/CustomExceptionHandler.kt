package io.correcta.core.web

import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.exceptions.ForbiddenException
import io.correcta.core.exceptions.InternalServerErrorException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.exceptions.PreconditionFailedException
import io.correcta.core.exceptions.ServiceUnavailableException
import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.web.error.ErrorResponse
import io.correcta.core.web.error.ValidationErrorResponse
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.validation.FieldError
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingRequestHeaderException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.resource.NoResourceFoundException

/**
 * Converts the exceptions of every module into [ErrorResponse] or [ValidationErrorResponse] bodies with Portuguese
 * messages. Domain exceptions keep their own message; framework exceptions get a fixed one.
 *
 * It also handles errors without a controller: the identity authentication filter calls the
 * `HandlerExceptionResolver` with a null handler.
 */
@RestControllerAdvice
class CustomExceptionHandler {

  private val log: Logger = LoggerFactory.getLogger(CustomExceptionHandler::class.java)

  @ExceptionHandler(MethodArgumentNotValidException::class)
  fun handleMethodArgumentNotValidException(exception: MethodArgumentNotValidException): ResponseEntity<ValidationErrorResponse> {
    val fieldErrors = exception.bindingResult.fieldErrors
    val errorList = fieldErrors.stream().map<String?> { obj: FieldError? -> obj!!.defaultMessage }.toList()

    val validationErrorResponse =
      ValidationErrorResponse(
        message = "A validação dos parâmetros da requisição falhou.",
        errors = fieldErrors.associate { it.field to (it.defaultMessage ?: "Valor inválido") },
      )

    log.warn("Validation errors : {} ; Parameters : {}", errorList, exception.bindingResult.target)

    return ResponseEntity.status(400)
      .body(validationErrorResponse)
  }

  @ExceptionHandler(HttpMessageNotReadableException::class)
  fun handleHttpMessageNotReadableException(exception: HttpMessageNotReadableException): ResponseEntity<ErrorResponse> {
    log.warn("Unreadable request body: {}", exception.mostSpecificCause.message)

    return ResponseEntity
      .status(400)
      .body(ErrorResponse("O corpo da requisição é inválido ou está malformado."))
  }

  @ExceptionHandler(BadRequestException::class)
  fun handleBadRequestException(exception: BadRequestException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(400)
    .body(ErrorResponse(exception.message))

  @ExceptionHandler(UnauthorizedException::class)
  fun handleUnauthorizedException(exception: UnauthorizedException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(401)
    .body(ErrorResponse(exception.message))

  @ExceptionHandler(ForbiddenException::class)
  fun handleForbiddenException(exception: ForbiddenException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(403)
    .body(ErrorResponse(exception.message))

  @ExceptionHandler(AuthorizationDeniedException::class)
  fun handleAuthorizationDeniedException(): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(403)
    .body(ErrorResponse("Você não tem permissão para acessar este recurso."))

  @ExceptionHandler(NoResourceFoundException::class)
  fun handleNoResourceFoundException(exception: NoResourceFoundException): ResponseEntity<ErrorResponse> {
    log.warn("No handler for {}", exception.resourcePath)

    return ResponseEntity
      .status(404)
      .body(ErrorResponse("O recurso solicitado não foi encontrado."))
  }

  @ExceptionHandler(NotFoundException::class)
  fun handleNotFoundException(exception: NotFoundException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(404)
    .body(ErrorResponse(exception.message))

  @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
  fun handleMethodNotSupportedException(exception: HttpRequestMethodNotSupportedException): ResponseEntity<ErrorResponse> {
    val supported = exception.supportedMethods?.joinToString(", ").orEmpty()

    log.warn("Method {} is not supported for this endpoint (supported: {})", exception.method, supported)

    val response = ResponseEntity.status(405)

    if (supported.isNotEmpty()) response.header("Allow", supported)

    return response.body(ErrorResponse("O método '${exception.method}' não é suportado por este endpoint."))
  }

  @ExceptionHandler(ConflictException::class)
  fun handleConflictException(exception: ConflictException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(409)
    .body(ErrorResponse(exception.message))

  @ExceptionHandler(DataIntegrityViolationException::class)
  fun handleDataIntegrityViolationException(exception: DataIntegrityViolationException): ResponseEntity<ErrorResponse> {
    log.warn("Data integrity violation: {}", exception.mostSpecificCause.message)

    return ResponseEntity
      .status(409)
      .body(ErrorResponse("A requisição não pôde ser concluída devido a um conflito com o estado atual do recurso."))
  }

  @ExceptionHandler(MissingRequestHeaderException::class)
  fun handleMissingRequestHeaderException(exception: MissingRequestHeaderException): ResponseEntity<ErrorResponse> {
    // RFC 6585: a required precondition header is missing -> 428.
    if (exception.headerName.equals("If-Match", ignoreCase = true)) {
      return ResponseEntity
        .status(428)
        .body(ErrorResponse("O cabeçalho If-Match é obrigatório para esta operação."))
    }

    return ResponseEntity
      .status(400)
      .body(ErrorResponse("O cabeçalho '${exception.headerName}' é obrigatório."))
  }

  @ExceptionHandler(PreconditionFailedException::class)
  fun handlePreconditionFailedException(exception: PreconditionFailedException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(412)
    .body(ErrorResponse(exception.message))

  @ExceptionHandler(HttpMediaTypeNotSupportedException::class)
  fun handleMediaTypeNotSupportedException(exception: HttpMediaTypeNotSupportedException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(415)
    .body(ErrorResponse("O tipo de conteúdo '${exception.contentType}' não é suportado por este endpoint."))

  @ExceptionHandler(ServiceUnavailableException::class)
  fun handleServiceUnavailableException(exception: ServiceUnavailableException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(503)
    .body(ErrorResponse(exception.message))

  @ExceptionHandler(InternalServerErrorException::class)
  fun handleInternalServerErrorException(exception: InternalServerErrorException): ResponseEntity<ErrorResponse> {
    log.error("Internal server error: ", exception)

    return ResponseEntity
      .status(500)
      .body(ErrorResponse("Ocorreu um erro interno no servidor. Por favor, tente novamente mais tarde."))
  }

  @ExceptionHandler(Exception::class)
  fun handleGenericException(exception: Exception): ResponseEntity<ErrorResponse> {
    log.error("An unexpected error occurred: ", exception)

    return ResponseEntity
      .status(500)
      .body(ErrorResponse("Ocorreu um erro inesperado. Por favor, tente novamente mais tarde."))
  }
}