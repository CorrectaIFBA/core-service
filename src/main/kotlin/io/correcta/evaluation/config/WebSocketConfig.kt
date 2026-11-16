package io.correcta.evaluation.config

import io.correcta.evaluation.websocket.PreviewHandshakeInterceptor
import io.correcta.evaluation.websocket.PreviewSocketHandler
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Configuration
import org.springframework.web.socket.config.annotation.EnableWebSocket
import org.springframework.web.socket.config.annotation.WebSocketConfigurer
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry

@Configuration
@EnableWebSocket
class WebSocketConfig(
  val previewSocketHandler: PreviewSocketHandler,
  @Value("\${evaluation.websocket.allowed-origins}") val allowedOrigins: List<String>,
) : WebSocketConfigurer {

  override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
    registry.addHandler(previewSocketHandler, "/ws/workspaces/*/previews")
      .addInterceptors(PreviewHandshakeInterceptor())
      .setAllowedOriginPatterns(*allowedOrigins.toTypedArray())
  }
}