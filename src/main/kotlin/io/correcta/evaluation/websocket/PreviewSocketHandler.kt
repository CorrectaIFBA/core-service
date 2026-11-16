package io.correcta.evaluation.websocket

import com.fasterxml.jackson.databind.ObjectMapper
import io.correcta.evaluation.entities.PreviewExecution
import io.correcta.evaluation.service.PreviewEvaluationService
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator
import org.springframework.web.socket.handler.TextWebSocketHandler
import java.util.concurrent.ConcurrentHashMap

@Component
class PreviewSocketHandler(
  val previewEvaluationService: PreviewEvaluationService,
  val objectMapper: ObjectMapper,
) : TextWebSocketHandler() {

  private val log: Logger = LoggerFactory.getLogger(PreviewSocketHandler::class.java)

  private val sessions = ConcurrentHashMap<String, MutableSet<WebSocketSession>>()

  override fun afterConnectionEstablished(session: WebSocketSession) {
    val safe = ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT)
    val workspaceId = session.workspaceId()

    sessions.computeIfAbsent(workspaceId) { ConcurrentHashMap.newKeySet() } += safe
    session.attributes[DECORATED] = safe

    val latest = runCatching { previewEvaluationService.findLatestPreviewExecution(workspaceId) }
      .onFailure { log.warn("Failed to read the latest preview of workspace {}.", workspaceId, it) }
      .getOrNull()
      ?.takeIf { it.studentProfileId == session.profileId() }

    send(safe, latest)
  }

  override fun handleTextMessage(session: WebSocketSession, message: TextMessage) {
    if (message.payload == "ping") {
      (session.attributes[DECORATED] as? WebSocketSession ?: session).sendMessage(TextMessage("pong"))
    }
  }

  override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
    val decorated = session.attributes[DECORATED] as? WebSocketSession ?: return

    sessions.computeIfPresent(session.workspaceId()) { _, set ->
      set -= decorated
      set.ifEmpty { null }
    }
  }

  fun broadcast(preview: PreviewExecution) {
    sessions[preview.workspaceId]
      ?.filter { it.profileId() == preview.studentProfileId }
      ?.forEach { send(it, preview) }
  }

  private fun send(session: WebSocketSession, preview: PreviewExecution?) {
    if (!session.isOpen) return

    try {
      val frame = PreviewSocketMessage(execution = preview?.let(PreviewExecutionView::of))

      session.sendMessage(TextMessage(objectMapper.writeValueAsString(frame)))
    } catch (exception: Exception) {
      log.debug("Failed to send preview to session {}; closing it.", session.id, exception)

      runCatching { session.close(CloseStatus.SESSION_NOT_RELIABLE) }
    }
  }

  private fun WebSocketSession.workspaceId() = attributes[PreviewHandshakeInterceptor.WORKSPACE_ID] as String

  private fun WebSocketSession.profileId() = attributes[PreviewHandshakeInterceptor.PROFILE_ID] as String

  companion object {
    private const val DECORATED = "decoratedSession"
    private const val SEND_TIME_LIMIT_MS = 10_000
    private const val BUFFER_SIZE_LIMIT = 4 * 1024 * 1024
  }
}