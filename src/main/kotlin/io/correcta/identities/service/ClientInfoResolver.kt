package io.correcta.identities.service

import io.correcta.identities.components.UserAgentParser
import io.correcta.identities.models.request.ClientInfo
import io.correcta.identities.utils.RequestExt.getClientIpAddress
import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Service

/** Builds the [ClientInfo] of a login request. */
@Service
class ClientInfoResolver(
  val userAgentParser: UserAgentParser,
  val geoIpService: GeoIpService,
) {

  /**
   * Reads the user agent and client IP of [request], parses the device and, for public addresses, looks up the geolocation.
   *
   * Throws [IllegalArgumentException] when the request has no IP address.
   */
  fun resolveClientInfo(request: HttpServletRequest): ClientInfo {
    val userAgent = request.getHeader("User-Agent")
    val ipAddress = request.getClientIpAddress() ?: throw IllegalArgumentException("IP address not found in request")

    val device = userAgentParser.parse(userAgent)
    val ipDetails = if (isAddressPrivateOrLocal(ipAddress)) null else geoIpService.lookupIpDetails(ipAddress)

    return ClientInfo(
      userAgent = userAgent,
      ipAddress = ipAddress,

      deviceType = device.deviceType,
      deviceName = device.deviceName,
      operatingSystem = device.operatingSystem,
      browser = device.browser,

      countryCode = ipDetails?.location?.countryCode,
      region = ipDetails?.location?.regionName,
      city = ipDetails?.location?.cityName,
    )
  }

  /** True for private, loopback and link-local IPv4 addresses. */
  fun isAddressPrivateOrLocal(ipAddress: String): Boolean = PRIVATE_IP_PATTERNS.any { it.matches(ipAddress) }

  companion object {
    private val PRIVATE_IP_PATTERNS = listOf(
      Regex("^10\\..*"),
      Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*"),
      Regex("^192\\.168\\..*"),
      Regex("^127\\..*"),
      Regex("^169\\.254\\..*"),
    )
  }
}