package io.correcta.core.mailer

/** Recipient of a transactional e-mail. */
data class RecipientRef(val email: String, val name: String? = null)