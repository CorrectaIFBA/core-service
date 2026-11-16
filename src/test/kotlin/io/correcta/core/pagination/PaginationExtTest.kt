package io.correcta.core.pagination

import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.pagination.PaginationExt.toPageRequest
import io.correcta.core.pagination.PaginationExt.toPagedResponse
import io.correcta.core.pagination.PaginationRequest
import org.junit.jupiter.api.Test
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PaginationExtTest {

  @Test
  fun `defaults sort by newest first`() {
    // sortBy stays null in the request; toPageRequest falls back to createdAt.
    val request = PaginationRequest()

    assertEquals(
      listOf<Any?>(0, 20, null, "desc"),
      listOf<Any?>(request.page, request.size, request.sortBy, request.sortDirection),
    )
    assertEquals(PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")), request.toPageRequest(setOf("createdAt")))
  }

  @Test
  fun `rejects a sort field outside the allowed set`() {
    val request = PaginationRequest(sortBy = "password")

    val e = assertFailsWith<BadRequestException> { request.toPageRequest(setOf("createdAt", "revision")) }

    assertEquals("Não é possível ordenar por 'password'. Campos permitidos: createdAt, revision", e.message)
  }

  @Test
  fun `maps a page and keeps the paging metadata`() {
    val request = PaginationRequest(page = 1, size = 2, sortBy = "revision", sortDirection = "ASC")
    val page = PageImpl(listOf(3, 4), request.toPageRequest(setOf("revision")), 5)

    val response = page.toPagedResponse { "r$it" }

    assertEquals(listOf("r3", "r4"), response.content)
    assertEquals(
      listOf<Any?>(1, 2, 5L, 3, "revision", "asc"),
      listOf<Any?>(response.page, response.size, response.totalElements, response.totalPages, response.sortBy, response.sortDirection),
    )
  }

  @Test
  fun `an unsorted page has no sort in the response`() {
    val response = PageImpl(listOf(1), PageRequest.of(0, 1), 1).toPagedResponse { it }

    assertNull(response.sortBy)
    assertNull(response.sortDirection)
  }
}