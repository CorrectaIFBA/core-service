package io.correcta.evaluation.messaging.evaluation

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import io.correcta.evaluation.api.messaging.EvaluationMessaging
import io.correcta.evaluation.api.messaging.TriggerEvaluationRequest
import io.correcta.evaluation.service.EvaluationService
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.amqp.core.Message
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.stereotype.Component

@Component
class EvaluationRequestedListener(
  val evaluationService: EvaluationService,
  val objectMapper: ObjectMapper,
) {

  private val log: Logger = LoggerFactory.getLogger(EvaluationRequestedListener::class.java)

  @RabbitListener(queues = [EvaluationMessaging.TRIGGER_EVALUATION_QUEUE])
  fun onEvaluationRequested(message: Message) {
    val request = objectMapper.readValue<TriggerEvaluationRequest>(message.body)

    log.info(
      "'{}' - Evaluation requested for assessment {} and student {}.",
      request.type,
      request.assessmentId,
      request.studentProfileId,
    )

    evaluationService.evaluate(request)
  }
}