package io.correcta.identities.utils

import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.pagination.PaginationExt.toPageRequest
import io.correcta.core.pagination.PaginationExt.toPagedResponse
import io.correcta.core.pagination.PaginationRequest
import io.correcta.identities.utils.DocumentNumberExt.normalizeDocumentNumber
import io.correcta.identities.utils.HashExt.toSha256Hash
import io.correcta.identities.utils.RequestExt.getClientIpAddress
import io.correcta.identities.utils.TokenExt.generateSecureStatelessToken
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.mock.web.MockHttpServletRequest
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class UtilsTest {

  @Test
  fun `normalizeDocumentNumber keeps only digits`() {
    assertEquals("52998224725", "529.982.247-25".normalizeDocumentNumber())
    assertEquals("", "abc".normalizeDocumentNumber())
  }

  @Test
  fun `sha-256 hash is a lowercase hexadecimal digest`() {
    assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", "hello".toSha256Hash())
  }

  @Test
  fun `generateSecureStatelessToken returns 64 random hexadecimal characters`() {
    val first = generateSecureStatelessToken()

    assertTrue(first.matches(Regex("[0-9a-f]{64}")))
    assertNotEquals(first, generateSecureStatelessToken())
  }

  @Test
  fun `getClientIpAddress prefers the first X-Forwarded-For address`() {
    val forwarded = MockHttpServletRequest().apply {
      addHeader("X-Forwarded-For", " 200.1.1.1 , 10.0.0.1")
      remoteAddr = "10.0.0.2"
    }
    val emptyHeader = MockHttpServletRequest().apply {
      addHeader("X-Forwarded-For", "")
      remoteAddr = "10.0.0.3"
    }
    val noHeader = MockHttpServletRequest().apply { remoteAddr = "10.0.0.4" }
    val emptyFirstEntry = MockHttpServletRequest().apply {
      addHeader("X-Forwarded-For", ",")
      remoteAddr = "10.0.0.5"
    }

    assertEquals("200.1.1.1", forwarded.getClientIpAddress())
    assertEquals("10.0.0.3", emptyHeader.getClientIpAddress())
    assertEquals("10.0.0.4", noHeader.getClientIpAddress())
    assertEquals("10.0.0.5", emptyFirstEntry.getClientIpAddress())
  }
}