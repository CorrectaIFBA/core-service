package io.correcta.identities.mailer

import io.correcta.core.mailer.MailerRabbitMQProperties
import io.correcta.core.mailer.RecipientRef
import io.correcta.core.mailer.SendTransactionalMailRequest
import io.correcta.core.mailer.TemplateRef
import io.correcta.core.mailer.TransactionalMailSender
import io.correcta.core.outbox.Outbox
import io.correcta.identities.config.properties.AccountActivationProperties
import io.correcta.identities.entities.AccountActivation
import io.correcta.identities.support.Fixtures
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test

class AccountActivationMailerTest {

  @Test
  fun `activation email is queued for the mailer exchange`() {
    val outbox = mockk<Outbox>(relaxed = true)
    val producer = AccountActivationMailer(
      TransactionalMailSender(outbox, MailerRabbitMQProperties("exchange", "routing")),
      AccountActivationProperties("https://correcta.dev/activate/"),
    )
    val profile = Fixtures.profile()
    val activation = AccountActivation(id = "activation-1", accountCredential = profile.accountCredential!!, tokenHash = "hash")

    producer.sendAccountActivationEmail(profile, activation, "raw-token")

    verify {
      outbox.enqueue(
        "exchange",
        "routing",
        SendTransactionalMailRequest(
          id = "account-activation-email-activation-1",
          to = listOf(RecipientRef(email = "ana@ifba.edu.br", name = "Ana")),
          subject = "Ana, ative a sua conta do Juíz Online do IFBA!",
          template = TemplateRef(bucket = "email-templates", key = "templates/activate-account/v1.html"),
          data = mapOf("activateUrl" to "https://correcta.dev/activate/raw-token", "login" to "ana"),
        ),
      )
    }
  }
}