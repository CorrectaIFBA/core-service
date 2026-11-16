package io.correcta.core.architecture

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals

/**
 * A module may import from another module only its `api` package. `core` imports no module.
 */
class ModuleBoundariesTest {

  private val modules = listOf("identities", "cohort", "assessment", "workspace", "evaluation")
  private val sources = File("src/main/kotlin/io/correcta")
  private val moduleImport = Regex("""^import io\.correcta\.(\w+)\.([\w.]+)""", RegexOption.MULTILINE)

  @Test
  fun `modules import only the api package of another module`() {
    val violations = (modules + "core").flatMap { owner ->
      File(sources, owner).walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
        moduleImport.findAll(file.readText())
          .filter { (target, path) -> target != owner && target in modules && (owner == "core" || !path.startsWith("api.")) }
          .map { "${file.relativeTo(sources)}: ${it.value}" }
      }
    }

    assertEquals(emptyList(), violations)
  }

  private operator fun MatchResult.component1() = groupValues[1]

  private operator fun MatchResult.component2() = groupValues[2]
}