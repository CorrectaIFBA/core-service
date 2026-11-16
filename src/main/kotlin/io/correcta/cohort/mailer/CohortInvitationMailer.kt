package io.correcta.cohort.mailer

import io.correcta.cohort.entities.CohortMembershipInvitation
import io.correcta.cohort.entities.CohortRole
import io.correcta.core.mailer.RecipientRef
import io.correcta.core.mailer.SendTransactionalMailRequest
import io.correcta.core.mailer.TemplateRef
import io.correcta.core.mailer.TransactionalMailSender
import io.correcta.identities.api.ProfileView
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Queues transactional e-mails on the mailer RabbitMQ exchange. */
@Component
class CohortInvitationMailer(
  val transactionalMailSender: TransactionalMailSender,
  @Value("\${mailer.app-url}") val appUrl: String,
) {

  /**
   * Queues the invitation e-mail for [invitee].
   *
   * The message is sent only after the current transaction commits. A broker failure is logged and does not fail the request.
   */
  fun sendCohortInvitationEmail(
    invitation: CohortMembershipInvitation,
    invitee: ProfileView,
    inviterName: String?,
  ) {
    val firstName = invitee.displayName.substringBefore(' ')
    val cohortName = invitation.cohort.title
    val request = SendTransactionalMailRequest(
      id = "cohort-invitation-email-${invitation.id}",
      to = listOf(RecipientRef(email = invitee.email, name = firstName)),
      subject = "$firstName, você foi convidado para a turma $cohortName no Correcta",
      template = TemplateRef(
        bucket = "email-templates",
        key = "templates/cohort-invitation/v1.html",
      ),
      data = mapOf(
        "firstName" to firstName,
        "cohortName" to cohortName,
        "role" to ROLE_LABEL.getValue(invitation.role),
        "inviterName" to inviterName,
        "expiresAt" to invitation.expiresAt?.let(EXPIRATION_FORMAT::format),
        "acceptUrl" to "${appUrl.trimEnd('/')}/classes/invitation/${invitation.cohort.id}",
      ),
    )

    transactionalMailSender.sendAfterCommit(request)
  }

  companion object {
    private val ROLE_LABEL = mapOf(
      CohortRole.STUDENT to "estudante",
      CohortRole.FACULTY to "docente",
    )

    private val EXPIRATION_FORMAT = DateTimeFormatter
      .ofPattern("d 'de' MMMM 'às' HH:mm", Locale.forLanguageTag("pt-BR"))
      .withZone(ZoneId.of("America/Bahia"))
  }
}