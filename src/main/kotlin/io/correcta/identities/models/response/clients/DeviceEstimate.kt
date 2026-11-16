package io.correcta.identities.models.response.clients

/** Estimated number of devices behind the address and its subnet. */
data class DeviceEstimate(
  val address: Int? = null,
  val subnet: Int? = null,
)