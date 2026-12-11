package io.correcta.core.utils

/** Source code helpers shared by the workspace and evaluation modules. */
object SourceCodeExt {

  private val LEADING_BLANK_LINES = Regex("""\A(?:[ \t]*\r?\n)+""")
  private val TRAILING_BLANK_LINES = Regex("""(?:\r?\n[ \t]*)+\z""")

  /**
   * This code without its leading and trailing blank lines. The LLM counts lines from the first one with text,
   * so code that starts with blank lines gets evidence positions a few lines off. The indentation of the first
   * line with text is kept.
   */
  fun String.trimBlankLines(): String = replace(LEADING_BLANK_LINES, "").replace(TRAILING_BLANK_LINES, "")
}