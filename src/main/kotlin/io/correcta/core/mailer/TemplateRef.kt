package io.correcta.core.mailer

/** Location of an e-mail template in object storage. */
data class TemplateRef(val bucket: String, val key: String)