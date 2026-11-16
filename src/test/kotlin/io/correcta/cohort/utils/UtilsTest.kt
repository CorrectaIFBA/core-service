package io.correcta.cohort.utils

import io.correcta.cohort.support.Fixtures
import io.correcta.cohort.utils.ExpirationExt.withinLifetime
import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.pagination.PaginationExt.toPageRequest
import io.correcta.core.pagination.PaginationExt.toPagedResponse
import io.correcta.core.pagination.PaginationRequest
import io.correcta.core.utils.SlugExt.toSlug
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.domain.Sort
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UtilsTest {

  @Test
  fun `defaults the expiration to the maximum lifetime`() {
    val before = Instant.now().plus(Duration.ofDays(30))
    val expiration = null.withinLifetime(Duration.ofDays(30))

    assertTrue(!expiration.isBefore(before))
  }

  @Test
  fun `keeps an expiration inside the lifetime`() {
    val expiration = Fixtures.future()

    assertEquals(expiration, expiration.withinLifetime(Duration.ofDays(30)))
  }

  @Test
  fun `rejects an expiration past the lifetime`() {
    val exception = assertThrows<BadRequestException> {
      Instant.now().plus(Duration.ofDays(31)).withinLifetime(Duration.ofDays(30))
    }

    assertEquals("A data de expiração deve ser de no máximo 30 dias a partir de agora.", exception.message)
  }
}