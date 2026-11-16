package io.correcta.core.config

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.security.web.FilterChainProxy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.test.context.ActiveProfiles
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Identity endpoints authenticate with the JWT in their own chain; the endpoints of every other module read the
 * gateway headers. An identity path missing from the identity chain would ignore the JWT and answer `401`.
 * This test checks every controller endpoint against the chain that handles it.
 */
@ActiveProfiles("test")
@SpringBootTest
class ModuleSecurityChainsTest(
  @Autowired val context: ApplicationContext,
  @Autowired val filterChainProxy: FilterChainProxy,
  @Autowired @Qualifier("requestMappingHandlerMapping") val handlerMapping: RequestMappingHandlerMapping,
) {

  /** Identity reads the JWT in its own chain; every other module reads the gateway headers. */
  private fun chainOf(module: String) = if (module == "identities") "identitiesFilterChain" else "gatewayHeadersFilterChain"

  @Test
  fun `every endpoint is handled by the chain of its module`() {
    val endpoints = handlerMapping.handlerMethods.filter { (_, handler) -> handler.beanType.packageName.startsWith("io.correcta.") }
    assertTrue(endpoints.isNotEmpty())

    endpoints.forEach { (info, handler) ->
      val module = handler.beanType.packageName.split('.')[2]
      val expected = context.getBean(chainOf(module), SecurityFilterChain::class.java)

      info.patternValues.forEach { pattern ->
        val request = MockHttpServletRequest(info.methodsCondition.methods.firstOrNull()?.name ?: "GET", pattern.replace(Regex("\\{[^}]+}"), "x"))

        assertEquals(expected, chainFor(request), "${handler.beanType.simpleName} $pattern")
      }
    }
  }

  @Test
  fun `the websocket and unknown paths use the gateway header chain`() {
    assertEquals(context.getBean("gatewayHeadersFilterChain"), chainFor(MockHttpServletRequest("GET", "/ws/workspaces/x/previews")))
    assertEquals(context.getBean("gatewayHeadersFilterChain"), chainFor(MockHttpServletRequest("GET", "/actuator/health")))
  }

  private fun chainFor(request: MockHttpServletRequest): SecurityFilterChain = filterChainProxy.filterChains.first { it.matches(request) }
}