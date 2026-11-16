package io.correcta.core.exceptions

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.ResponseStatus

/** Thrown when a service this one depends on cannot answer; mapped to HTTP 503. */
@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
class ServiceUnavailableException(
  override val message: String = "Um serviço necessário está indisponível no momento. Tente novamente mais tarde.",
) : RuntimeException(message)