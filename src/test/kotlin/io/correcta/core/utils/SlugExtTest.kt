package io.correcta.core.utils

import io.correcta.core.utils.SlugExt.toSlug
import io.correcta.core.utils.SlugExt.uniqueSlug
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SlugExtTest {

  @Test
  fun `slugs drop accents and symbols and fall back when empty`() {
    assertEquals("introducao-a-computacao", "  Introdução à Computação!  ".toSlug("turma"))
    assertEquals("turma", "!!!".toSlug("turma"))
    assertEquals("a".repeat(150), "a".repeat(200).toSlug("x"))
  }

  @Test
  fun `unique slugs add the first free suffix`() {
    assertEquals("base", uniqueSlug("base") { false })
    assertEquals("base-3", uniqueSlug("base") { it != "base-3" })
  }
}