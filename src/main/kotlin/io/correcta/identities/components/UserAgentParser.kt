package io.correcta.identities.components

import io.correcta.identities.models.request.DeviceInfo
import nl.basjes.parse.useragent.UserAgent
import nl.basjes.parse.useragent.UserAgentAnalyzer
import org.springframework.stereotype.Component

/** Extracts device, operating system and browser information from `User-Agent` headers with Yauaa. */
@Component
class UserAgentParser {

  private val analyzer: UserAgentAnalyzer = UserAgentAnalyzer
    .newBuilder()
    .hideMatcherLoadStats()
    .withCache(10_000)
    .build()

  /**
   * Parses [userAgent] into a [DeviceInfo].
   *
   * Returns an empty [DeviceInfo] when [userAgent] is null or blank. Unknown values are returned as `null`.
   */
  fun parse(userAgent: String?): DeviceInfo {
    if (userAgent.isNullOrBlank()) {
      return DeviceInfo()
    }

    val parsed = analyzer.parse(userAgent)

    return DeviceInfo(
      deviceType = parsed.valueOrNull("DeviceClass"),
      deviceName = buildDeviceName(parsed),
      operatingSystem = buildOperatingSystem(parsed),
      browser = buildBrowser(parsed),
    )
  }

  private fun buildDeviceName(parsed: UserAgent): String? = listOfNotNull(parsed.valueOrNull("DeviceBrand"), parsed.valueOrNull("DeviceName"))
    .distinct()
    .joinToString(" ")
    .ifBlank { null }

  private fun buildOperatingSystem(parsed: UserAgent): String? = joinNameAndVersion(parsed, "OperatingSystemName", "OperatingSystemVersion")

  private fun buildBrowser(parsed: UserAgent): String? = joinNameAndVersion(parsed, "AgentName", "AgentVersion")

  private fun joinNameAndVersion(parsed: UserAgent, nameField: String, versionField: String): String? = listOfNotNull(parsed.valueOrNull(nameField), parsed.valueOrNull(versionField))
    .joinToString(" ")
    .ifBlank { null }

  /** Field value, or null when it is blank or one of the placeholders Yauaa uses for unknown values. */
  private fun UserAgent.valueOrNull(field: String): String? = getValue(field)
    ?.takeUnless { it.isBlank() || it.equals("Unknown", ignoreCase = true) || it.equals("Hacker", ignoreCase = true) }
}