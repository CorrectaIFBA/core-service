package io.correcta.core.security

import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.security.annotations.IsProfileType
import org.aspectj.lang.JoinPoint
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.annotation.Before
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.stereotype.Component

/** Enforces [IsLoggedUser] (`401`) and [IsProfileType] (`403`) on the controller methods of every module. */
@Aspect
@Component
class SecurityAspect(
  private val scopeEvaluator: ScopeEvaluatorComponent,
) {

  @Before("execution(* io.correcta..controllers..*(..))")
  fun authorize(joinPoint: JoinPoint) {
    val isLoggedUser = SecurityAnnotations.find<IsLoggedUser>(joinPoint)
    if (isLoggedUser != null && !scopeEvaluator.isLoggedUser()) {
      throw UnauthorizedException("É necessário estar autenticado para acessar este recurso.")
    }

    val isProfileType = SecurityAnnotations.find<IsProfileType>(joinPoint)
    if (isProfileType != null && !scopeEvaluator.isAnyProfileType(*isProfileType.profileType)) {
      throw AuthorizationDeniedException("Você não tem permissão para acessar este recurso.")
    }
  }
}