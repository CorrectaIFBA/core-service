package io.correcta.identities.models.response.clients

import com.fasterxml.jackson.annotation.JsonProperty

/** Geolocation returned by proxycheck.io. */
data class Location(
  @JsonProperty("continent_name")
  val continentName: String? = null,

  @JsonProperty("continent_code")
  val continentCode: String? = null,

  @JsonProperty("country_name")
  val countryName: String? = null,

  @JsonProperty("country_code")
  val countryCode: String? = null,

  @JsonProperty("region_name")
  val regionName: String? = null,

  @JsonProperty("region_code")
  val regionCode: String? = null,

  @JsonProperty("city_name")
  val cityName: String? = null,

  @JsonProperty("postal_code")
  val postalCode: String? = null,

  val latitude: Double? = null,
  val longitude: Double? = null,
  val timezone: String? = null,
  val currency: Currency? = null,
)