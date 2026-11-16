package io.correcta.core.mailer

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals

class MailerRabbitMQPropertiesTest {

  @Test
  fun `defaults point to the transactional mail sender`() {
    val defaults = MailerRabbitMQProperties()

    assertEquals("send-transactional-mail-exchange", defaults.exchange)
    assertEquals("send-transactional-mail-routing-key", defaults.routingKey)
  }

  @Test
  fun `values must be short and not blank`() {
    assertThrows<IllegalArgumentException> { MailerRabbitMQProperties(exchange = " ") }
    assertThrows<IllegalArgumentException> { MailerRabbitMQProperties(exchange = "a".repeat(201)) }
    assertThrows<IllegalArgumentException> { MailerRabbitMQProperties(routingKey = "") }
    assertThrows<IllegalArgumentException> { MailerRabbitMQProperties(routingKey = "a".repeat(201)) }
  }
}