package io.correcta.evaluation.websocket

import io.correcta.core.security.ProfilePrincipal
import org.springframework.http.HttpStatus
import org.springframework.http.server.ServerHttpRequest
import org.springframework.http.server.ServerHttpResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.socket.WebSocketHandler
import org.springframework.web.socket.server.HandshakeInterceptor

class PreviewHandshakeInterceptor : HandshakeInterceptor {

  override fun beforeHandshake(
    request: ServerHttpRequest,
    response: ServerHttpResponse,
    wsHandler: WebSocketHandler,
    attributes: MutableMap<String, Any>,
  ): Boolean {
    val principal = SecurityContextHolder.getContext().authentication?.principal as? ProfilePrincipal

    if (principal == null) {
      response.setStatusCode(HttpStatus.UNAUTHORIZED)

      return false
    }

    if (!principal.profileType.equals(STUDENT, ignoreCase = true)) {
      response.setStatusCode(HttpStatus.FORBIDDEN)

      return false
    }

    val workspaceId = WORKSPACE_PATH.find(request.uri.path)?.groupValues?.get(1)

    if (workspaceId.isNullOrBlank()) {
      response.setStatusCode(HttpStatus.NOT_FOUND)

      return false
    }

    attributes[PROFILE_ID] = principal.profileId
    attributes[WORKSPACE_ID] = workspaceId

    return true
  }

  override fun afterHandshake(request: ServerHttpRequest, response: ServerHttpResponse, wsHandler: WebSocketHandler, exception: Exception?) {}

  companion object {
    const val PROFILE_ID = "profileId"
    const val WORKSPACE_ID = "workspaceId"
    private const val STUDENT = "STUDENT"
    private val WORKSPACE_PATH = Regex("/ws/workspaces/([^/]+)/previews/?$")
  }
}