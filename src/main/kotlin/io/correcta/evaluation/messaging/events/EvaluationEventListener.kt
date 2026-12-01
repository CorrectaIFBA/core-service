package io.correcta.evaluation.messaging.events

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import io.correcta.evaluation.api.messaging.EvaluationMessaging
import io.correcta.evaluation.messaging.events.models.EvaluationEvent
import io.correcta.evaluation.service.EvaluationService
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.amqp.core.Message
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.stereotype.Component

/*
 * Consumes the evaluation events evaluation-worker publishes to RabbitMQ.
 * The queue has a single active consumer and this listener runs one consumer
 * thread, so the events of one dispatch are applied in order across replicas.
 * Delivery is at least once: handling skips events already applied
 * (see sequenceNumber). A message that is not a valid event is logged and skipped.
 * A failure while applying is retried in place, then dead-lettered
 * (see spring.rabbitmq.listener.simple.*).
 */
@Component
class EvaluationEventListener(
  val evaluationService: EvaluationService,
  val objectMapper: ObjectMapper,
) {

  private val log: Logger = LoggerFactory.getLogger(EvaluationEventListener::class.java)

  @RabbitListener(id = "evaluation-events", queues = [EvaluationMessaging.EVALUATION_EVENTS_QUEUE], concurrency = "1")
  fun onEvaluationEvent(message: Message) {
    val event = try {
      objectMapper.readValue<EvaluationEvent>(message.body)
    } catch (exception: JsonProcessingException) {
      log.error("Skipping invalid evaluation event (message {}).", message.messageProperties.messageId, exception)

      return
    }

    log.debug("'{}' - {} #{} for {}.", event.dispatchingType, event::class.simpleName, event.sequenceNumber, event.dispatcherId)

    evaluationService.onEvaluationEvent(event)
  }
}