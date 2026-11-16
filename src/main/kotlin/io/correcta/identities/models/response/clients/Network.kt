package io.correcta.identities.models.response.clients

/** Network data returned by proxycheck.io. */
data class Network(
  val asn: String? = null,
  val range: String? = null,
  val hostname: String? = null,
  val provider: String? = null,
  val organisation: String? = null,
  val type: String? = null,
)