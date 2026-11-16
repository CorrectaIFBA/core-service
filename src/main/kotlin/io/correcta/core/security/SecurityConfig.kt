package io.correcta.core.security

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter

/**
 * Stateless security chain for every path the identity module does not own.
 *
 * The gateway authenticates the caller through identity `GET /account/me` and sets the [IdentityHeaders];
 * [HeaderAuthenticationFilter] turns them into a [ProfilePrincipal]. The identity paths have their own chain, checked
 * first (`io.correcta.identities.security.IdentitySecurityConfig`), because they read the JWT instead.
 * Authorization happens in [SecurityAspect], so every request passes the chain.
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

  @Bean
  @Order(Ordered.LOWEST_PRECEDENCE)
  fun gatewayHeadersFilterChain(http: HttpSecurity): SecurityFilterChain {
    http.authorizeHttpRequests { it.anyRequest().permitAll() }
    http.sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
    http.httpBasic { it.disable() }
    http.formLogin { it.disable() }
    http.anonymous { it.disable() }
    http.csrf { it.disable() }
    http.addFilterBefore(HeaderAuthenticationFilter(), UsernamePasswordAuthenticationFilter::class.java)

    return http.build()
  }
}