package io.correcta.core.support

import io.correcta.core.security.ProfilePrincipal
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockHttpServletRequestDsl

/** Sends the request as an authenticated profile, without a token. `JwtAuthenticationTests` covers the token itself. */
fun MockHttpServletRequestDsl.asProfile(profileId: String, profileType: String? = null) {
  with(authentication(UsernamePasswordAuthenticationToken(ProfilePrincipal(profileId, profileType), null, emptyList())))
}