package io.correcta.core.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import java.time.Clock

/**
 * Enables the scheduled jobs (session sweeper, outbox relays) and provides the application clock.
 *
 * Replaces the `clock` beans that assessment, workspace and evaluation declared each. Tests replace this bean to
 * control time.
 */
@Configuration
@EnableScheduling
class SchedulingConfig {

  /** UTC clock used for session times and outbox rows. */
  @Bean
  fun clock(): Clock = Clock.systemUTC()
}