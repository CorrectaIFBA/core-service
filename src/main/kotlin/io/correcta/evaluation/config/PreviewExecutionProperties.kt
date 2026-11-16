package io.correcta.evaluation.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties("preview")
data class PreviewExecutionProperties(
  val lockLease: Duration = Duration.ofMinutes(2),
  val activeTtl: Duration = Duration.ofMinutes(10),
  val retainedTtl: Duration = Duration.ofDays(7),
  val allowedLanguages: Set<String> = emptySet(),
)