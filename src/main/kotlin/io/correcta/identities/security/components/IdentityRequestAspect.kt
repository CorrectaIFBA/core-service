package io.correcta.identities.security.components

import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.security.SecurityAnnotations
import io.correcta.identities.security.annotations.IsAccountActivationRequest
import io.correcta.identities.security.components.providers.activation.models.ActivationRequestPrincipal
import org.aspectj.lang.JoinPoint
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.annotation.Before
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component

/**
 * Enforces the identity-only annotation [IsAccountActivationRequest], answering `401`.
 *
 * `@IsLoggedUser` and `@IsProfileType` are enforced for every module by [io.correcta.core.security.SecurityAspect].
 */
@Aspect
@Component
class IdentityRequestAspect {

  @Before("execution(* io.correcta.identities.controllers..*(..))")
  fun authorize(joinPoint: JoinPoint) {
    if (SecurityAnnotations.find<IsAccountActivationRequest>(joinPoint) != null && currentPrincipal() !is ActivationRequestPrincipal) {
      throw UnauthorizedException("É necessário estar autenticado para acessar este recurso.")
    }
  }

  private fun currentPrincipal(): Any? = SecurityContextHolder.getContext().authentication
    ?.takeIf { it.isAuthenticated }
    ?.principal
}