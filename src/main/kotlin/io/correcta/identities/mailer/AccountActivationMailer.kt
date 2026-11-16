package io.correcta.identities.mailer

import io.correcta.core.mailer.RecipientRef
import io.correcta.core.mailer.SendTransactionalMailRequest
import io.correcta.core.mailer.TemplateRef
import io.correcta.core.mailer.TransactionalMailSender
import io.correcta.identities.config.properties.AccountActivationProperties
import io.correcta.identities.entities.AccountActivation
import io.correcta.identities.entities.InstitutionalProfile
import org.springframework.stereotype.Component

/** Publishes transactional e-mail requests to the mailer service through RabbitMQ. */
@Component
class AccountActivationMailer(
  val transactionalMailSender: TransactionalMailSender,
  val accountActivationProperties: AccountActivationProperties,
) {

  /** Sends the account activation e-mail of [profile], with the link that contains the raw [token] of [activation]. */
  fun sendAccountActivationEmail(
    profile: InstitutionalProfile,
    activation: AccountActivation,
    token: String,
  ) {
    val firstName = profile.person.firstName
    val recipient = RecipientRef(
      email = profile.email,
      name = firstName,
    )

    transactionalMailSender.send(
      SendTransactionalMailRequest(
        id = "account-activation-email-${activation.id}",
        to = listOf(recipient),
        subject = "$firstName, ative a sua conta do Juíz Online do IFBA!",
        template = TemplateRef(
          bucket = "email-templates",
          key = "templates/activate-account/v1.html",
        ),
        data = mapOf(
          "activateUrl" to accountActivationProperties.activationUrl(token),
          "login" to activation.accountCredential.login,
        ),
      ),
    )
  }
}