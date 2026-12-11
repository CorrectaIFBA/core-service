package io.correcta.evaluation.entities

import jakarta.persistence.Column
import jakarta.persistence.Embeddable

/**
 * Range of the source code an evidence points at. Lines and columns start at 1.
 * Columns are null when the gateway sent a whole-line range.
 */
@Embeddable
class SourcePosition(
  @Column(name = "start_line", nullable = false)
  var startLine: Int,

  @Column(name = "start_column")
  var startColumn: Int? = null,

  @Column(name = "end_line", nullable = false)
  var endLine: Int,

  @Column(name = "end_column")
  var endColumn: Int? = null,
) {

  companion object {
    private val LINE_AND_COLUMN = Regex("""^(\d+):(\d+)-(\d+):(\d+)$""")
    private val LINE = Regex("""^(\d+)-(\d+)$""")

    /**
     * Parses `{init-line}:{init-column}-{finish-line}:{finish-column}` or `{init-line}-{finish-line}`.
     * Throws [IllegalArgumentException] on any other text, or when the range ends before it starts.
     */
    fun parse(text: String): SourcePosition {
      val position = LINE_AND_COLUMN.matchEntire(text)?.destructured?.let { (startLine, startColumn, endLine, endColumn) ->
        SourcePosition(startLine.toInt(), startColumn.toInt(), endLine.toInt(), endColumn.toInt())
      } ?: LINE.matchEntire(text)?.destructured?.let { (startLine, endLine) ->
        SourcePosition(startLine = startLine.toInt(), endLine = endLine.toInt())
      } ?: throw IllegalArgumentException("Invalid source position: $text")

      require(position.isValid()) { "Invalid source position: $text" }

      return position
    }
  }

  private fun isValid(): Boolean {
    if (startLine !in 1..endLine) return false
    if (startColumn == null) return true

    return startColumn!! >= 1 && endColumn!! >= 1 && (endLine > startLine || endColumn!! >= startColumn!!)
  }

  /** Back to the gateway format. */
  override fun toString(): String = if (startColumn == null) "$startLine-$endLine" else "$startLine:$startColumn-$endLine:$endColumn"
}