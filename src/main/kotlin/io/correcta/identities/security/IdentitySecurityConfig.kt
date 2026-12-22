package io.correcta.identities.security

import com.fasterxml.jackson.databind.ObjectMapper
import io.correcta.identities.security.components.providers.activation.ActivationRequestAuthenticationProvider
import io.correcta.identities.security.components.providers.profile.ProfileAuthenticationProvider
import io.correcta.identities.security.filter.AuthenticationFilter
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import org.springframework.web.servlet.HandlerExceptionResolver

/**
 * Security chain of every path of the application.
 *
 * [AuthenticationFilter] reads the JWT or the activation token. No identity header is trusted. The controller
 * annotations are enforced by [io.correcta.core.security.SecurityAspect] and
 * [io.correcta.identities.security.components.IdentityRequestAspect], so every request passes the chain.
 */
@Configuration
@EnableWebSecurity
class IdentitySecurityConfig(
  private val activationRequestAuthenticationProvider: ActivationRequestAuthenticationProvider,
  private val profileAuthenticationProvider: ProfileAuthenticationProvider,
  private val objectMapper: ObjectMapper,
  @Qualifier("handlerExceptionResolver")
  private val handlerExceptionResolver: HandlerExceptionResolver,
  @Value("\${security.allowed-origins}")
  private val allowedOriginPatterns: List<String>,
) {

  /** CORS for the trusted front-end origins, with credentials. */
  @Bean
  fun corsConfigurationSource(): CorsConfigurationSource {
    val configuration = CorsConfiguration()
    configuration.allowedOriginPatterns = allowedOriginPatterns
    configuration.allowedMethods = listOf("*")
    configuration.allowedHeaders = listOf("*")
    // The workspace endpoints answer the draft revision in the ETag.
    configuration.exposedHeaders = listOf("ETag")
    configuration.allowCredentials = true

    val source = UrlBasedCorsConfigurationSource()
    source.registerCorsConfiguration("/**", configuration)
    return source
  }

  /** Stateless filter chain without basic auth, form login, anonymous authentication or CSRF. */
  @Bean
  fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
    http.cors { }
    http.authorizeHttpRequests {
      it.anyRequest().permitAll()
    }
    http.sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
    http.httpBasic { it.disable() }
    http.formLogin { it.disable() }
    http.anonymous { it.disable() }
    http.csrf { it.disable() }
    http.addFilterBefore(
      AuthenticationFilter(
        activationRequestAuthenticationProvider,
        profileAuthenticationProvider,
        allowedOriginPatterns,
        handlerExceptionResolver,
      ),
      UsernamePasswordAuthenticationFilter::class.java,
    )

    return http.build()
  }
}