package io.correcta.workspace.messaging

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import io.correcta.assessment.api.messaging.QuestionItemsEditedMessage
import io.correcta.assessment.api.messaging.QuestionMessaging
import io.correcta.workspace.service.ReevaluationService
import org.springframework.amqp.core.Message
import org.springframework.amqp.rabbit.annotation.RabbitListener
import org.springframework.stereotype.Component

/** Consumes `question.items-edited`: evaluates the submissions of the question again, only for what changed. */
@Component
class QuestionItemsEditedListener(
  val reevaluationService: ReevaluationService,
  val objectMapper: ObjectMapper,
) {

  @RabbitListener(queues = [QuestionMessaging.ITEMS_EDITED_QUEUE])
  fun onQuestionItemsEdited(message: Message) {
    val edited = objectMapper.readValue<QuestionItemsEditedMessage>(message.body)

    reevaluationService.reevaluateQuestion(edited.assessmentId, edited.questionId, edited.testcaseIds, edited.criteriaEdited)
  }
}