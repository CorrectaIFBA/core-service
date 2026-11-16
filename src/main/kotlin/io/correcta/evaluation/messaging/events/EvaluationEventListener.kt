package io.correcta.evaluation.messaging.events

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import io.correcta.evaluation.messaging.events.models.EvaluationEvent
import io.correcta.evaluation.service.EvaluationService
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component

/*
 * Consumes the evaluation events evaluation-worker publishes to Kafka.
 * Records are keyed by dispatcherId, so the events of one dispatch arrive in
 * order. Delivery is at least once: handling skips events already applied
 * (see sequenceNumber). A record that is not a valid event is logged and skipped.
 */
@Component
class EvaluationEventListener(
  val evaluationService: EvaluationService,
  val objectMapper: ObjectMapper,
) {

  private val log: Logger = LoggerFactory.getLogger(EvaluationEventListener::class.java)

  @KafkaListener(
    id = "evaluation-events",
    topics = ["\${evaluation.kafka.topic}"],
    autoStartup = "\${evaluation.kafka.listener-auto-startup:true}",
  )
  fun onEvaluationEvent(record: ConsumerRecord<String, String>) {
    val event = try {
      objectMapper.readValue<EvaluationEvent>(record.value())
    } catch (exception: JsonProcessingException) {
      log.error(
        "Skipping invalid evaluation event (key {}, partition {}, offset {}).",
        record.key(),
        record.partition(),
        record.offset(),
        exception,
      )

      return
    }

    log.debug("'{}' - {} #{} for {}.", event.dispatchingType, event::class.simpleName, event.sequenceNumber, event.dispatcherId)

    evaluationService.onEvaluationEvent(event)
  }
}