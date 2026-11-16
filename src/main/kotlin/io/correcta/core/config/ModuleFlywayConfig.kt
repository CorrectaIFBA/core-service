package io.correcta.core.config

import org.flywaydb.core.Flyway
import org.springframework.beans.factory.InitializingBean
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryDependsOnPostProcessor
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import javax.sql.DataSource

/**
 * Runs Flyway once per module, each in its own PostgreSQL schema.
 *
 * Every module keeps its migrations in `db/migration/<schema>` and its history in `<schema>.flyway_schema_history`,
 * as it had in its own database. The migrations run before the `EntityManagerFactory`, so `ddl-auto=validate`
 * sees the final schema. Turn off with `spring.flyway.enabled=false` (tests on H2).
 */
@Configuration
@ConditionalOnProperty("spring.flyway.enabled", matchIfMissing = true)
class ModuleFlywayConfig {

  @Bean
  fun moduleFlywayMigrations(
    dataSource: DataSource,
    @Value("\${spring.flyway.baseline-on-migrate:true}") baselineOnMigrate: Boolean,
    @Value("\${spring.flyway.baseline-version:0}") baselineVersion: String,
  ): ModuleFlywayMigrations = ModuleFlywayMigrations(
    MODULE_SCHEMAS.map { schema ->
      Flyway.configure()
        .dataSource(dataSource)
        .schemas(schema)
        .locations("classpath:db/migration/$schema")
        .baselineOnMigrate(baselineOnMigrate)
        .baselineVersion(baselineVersion)
        .load()
    },
  )

  /** Migrates every module schema, in [MODULE_SCHEMAS] order. */
  class ModuleFlywayMigrations(val flyways: List<Flyway>) : InitializingBean {
    override fun afterPropertiesSet() {
      flyways.forEach { it.migrate() }
    }
  }

  companion object {
    /**
     * Schemas, in migration order. `core` comes first: the assessment, workspace and evaluation migrations move their
     * outbox rows into `core.outbox_messages`.
     */
    val MODULE_SCHEMAS = listOf("core", "identity", "cohort", "assessment", "workspace", "evaluation")

    /** Makes the `EntityManagerFactory` wait for [ModuleFlywayMigrations]. */
    @Bean
    @JvmStatic
    fun entityManagerFactoryDependsOnModuleFlyway(): EntityManagerFactoryDependsOnPostProcessor = EntityManagerFactoryDependsOnPostProcessor("moduleFlywayMigrations")
  }
}