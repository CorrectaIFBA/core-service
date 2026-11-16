package io.correcta.identities.controllers.impl

import io.correcta.core.security.ProfilePrincipal
import io.correcta.identities.controllers.AuthenticationController
import io.correcta.identities.models.request.LoginUserRequest
import io.correcta.identities.models.request.RefreshTokenRequest
import io.correcta.identities.models.response.TokenResponse
import io.correcta.identities.service.AuthenticationService
import io.correcta.identities.service.ClientInfoResolver
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/** Implementation of [AuthenticationController] that delegates to [AuthenticationService]. */
@RestController
class AuthenticationControllerImpl(
  val authenticationService: AuthenticationService,
  val clientInfoResolver: ClientInfoResolver,
) : AuthenticationController {
  override fun loginUser(
    request: HttpServletRequest,
    body: LoginUserRequest,
  ): ResponseEntity<TokenResponse> {
    val clientInfo = clientInfoResolver.resolveClientInfo(request)

    val tokenResponse = authenticationService.loginWithPassword(
      request = body,
      clientInfo = clientInfo,
    )

    return ResponseEntity.ok(tokenResponse)
  }

  override fun logoutUser(principal: ProfilePrincipal): ResponseEntity<Void> {
    authenticationService.logout(
      sessionId = principal.requireSessionId(),
    )

    return ResponseEntity.noContent().build()
  }

  override fun refreshAccessToken(request: RefreshTokenRequest): ResponseEntity<TokenResponse> {
    val tokenResponse = authenticationService.refreshTokens(
      rawRefreshToken = request.refreshToken,
    )

    return ResponseEntity.ok(tokenResponse)
  }
}