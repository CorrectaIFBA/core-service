package io.correcta.evaluation.messaging.questions

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import io.correcta.assessment.api.messaging.QuestionItemsDeletedMessage
import io.correcta.assessment.api.messaging.QuestionMessaging
import io.correcta.evaluation.service.FinalEvaluationService
import org.springframework.amqp.core.Message
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.stereotype.Component

/** Consumes `question.items-deleted`: removes the results of deleted test cases and criteria from the submissions. */
@Component
class QuestionItemsDeletedListener(
  val finalEvaluationService: FinalEvaluationService,
  val objectMapper: ObjectMapper,
) {

  @RabbitListener(queues = [QuestionMessaging.ITEMS_DELETED_QUEUE])
  fun onQuestionItemsDeleted(message: Message) {
    val deleted = objectMapper.readValue<QuestionItemsDeletedMessage>(message.body)

    finalEvaluationService.removeResults(deleted.assessmentId, deleted.questionId, deleted.testcaseIds, deleted.criterionIds)
  }
}