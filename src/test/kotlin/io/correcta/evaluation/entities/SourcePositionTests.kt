package io.correcta.evaluation.entities

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SourcePositionTests {

  @Test
  fun `parses a range with lines and columns`() {
    val position = SourcePosition.parse("10:4-10:25")

    assertEquals(10, position.startLine)
    assertEquals(4, position.startColumn)
    assertEquals(10, position.endLine)
    assertEquals(25, position.endColumn)
    assertEquals("10:4-10:25", position.toString())
  }

  @Test
  fun `parses a range of whole lines`() {
    val position = SourcePosition.parse("42-47")

    assertEquals(42, position.startLine)
    assertNull(position.startColumn)
    assertEquals(47, position.endLine)
    assertNull(position.endColumn)
    assertEquals("42-47", position.toString())
  }

  @Test
  fun `accepts a multi-line range whose end column is before its start column`() {
    assertEquals("15:9-19:3", SourcePosition.parse("15:9-19:3").toString())
  }

  @Test
  fun `rejects other formats and backward ranges`() {
    listOf("", "42", "42-", "10:4-25", "10:4", " 42-47", "a-b", "0-3", "47-42", "10:25-10:4", "10:0-10:3")
      .forEach { assertFailsWith<IllegalArgumentException>(it) { SourcePosition.parse(it) } }
  }
}