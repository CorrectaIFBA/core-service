package io.correcta.identities.models.response.clients

import com.fasterxml.jackson.annotation.JsonProperty
import java.time.Instant

/** Proxy, VPN and risk detections returned by proxycheck.io. */
data class Detections(
  val proxy: Boolean? = null,
  val vpn: Boolean? = null,
  val compromised: Boolean? = null,
  val scraper: Boolean? = null,
  val tor: Boolean? = null,
  val hosting: Boolean? = null,
  val anonymous: Boolean? = null,
  val risk: Int? = null,
  val confidence: Int? = null,

  @JsonProperty("first_seen")
  val firstSeen: Instant? = null,

  @JsonProperty("last_seen")
  val lastSeen: Instant? = null,

  @JsonProperty("times_seen")
  val timesSeen: Int? = null,
)