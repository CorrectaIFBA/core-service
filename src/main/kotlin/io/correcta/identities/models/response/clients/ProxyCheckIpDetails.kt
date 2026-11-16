package io.correcta.identities.models.response.clients

import com.fasterxml.jackson.annotation.JsonProperty
import java.time.Instant

/** Details of one IP address returned by proxycheck.io. */
data class ProxyCheckIpDetails(
  val network: Network? = null,
  val location: Location? = null,

  @JsonProperty("device_estimate")
  val deviceEstimate: DeviceEstimate? = null,

  val detections: Detections? = null,

  @JsonProperty("detection_history")
  val detectionHistory: Any? = null,

  @JsonProperty("attack_history")
  val attackHistory: Any? = null,

  val operator: Any? = null,

  @JsonProperty("last_updated")
  val lastUpdated: Instant? = null,
)