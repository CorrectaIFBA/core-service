package io.correcta.core.utils

import io.correcta.core.utils.SourceCodeExt.trimBlankLines
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SourceCodeExtTest {

  @Test
  fun `blank lines around the code are dropped and the indentation of the first line is kept`() {
    assertEquals("  int x;\n\nint y;", "\n \t\r\n  int x;\n\nint y;\n\n  \n".trimBlankLines())
    assertEquals("int x;\r\nint y;", "\r\nint x;\r\nint y;\r\n".trimBlankLines())
    assertEquals("int x;", "int x;".trimBlankLines())
  }
}