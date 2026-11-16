package io.correcta.evaluation.service

import com.fasterxml.jackson.databind.ObjectMapper
import io.correcta.core.exceptions.NotFoundException
import io.correcta.evaluation.entities.PreviewExecutionStatus
import io.correcta.evaluation.messaging.evaluation.CancelDispatchRequest
import io.correcta.evaluation.messaging.evaluation.CancelMessaging
import org.slf4j.LoggerFactory
import org.springframework.amqp.core.Message
import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.stereotype.Service

@Service
class PreviewCancelService(
  val previewEvaluationService: PreviewEvaluationService,
  val rabbitTemplate: RabbitTemplate,
  val objectMapper: ObjectMapper,
) {

  fun cancel(executionId: String, profileId: String) {
    val preview = previewEvaluationService.findPreviewExecution(executionId)
      ?.takeIf { it.studentProfileId == profileId }
      ?: throw NotFoundException("Execução não encontrada.")

    if (preview.status != PreviewExecutionStatus.QUEUED && preview.status != PreviewExecutionStatus.RUNNING) {
      log.info("Preview execution {} already {}; nothing to cancel.", executionId, preview.status)

      return
    }

    val properties = MessageProperties().apply {
      contentType = MessageProperties.CONTENT_TYPE_JSON
      contentEncoding = "UTF-8"
    }
    val body = objectMapper.writeValueAsBytes(CancelDispatchRequest(dispatcherId = executionId))

    rabbitTemplate.send(CancelMessaging.EXCHANGE, "", Message(body, properties))

    log.info("Cancellation of preview execution {} requested.", executionId)
  }

  companion object {
    private val log = LoggerFactory.getLogger(PreviewCancelService::class.java)
  }
}