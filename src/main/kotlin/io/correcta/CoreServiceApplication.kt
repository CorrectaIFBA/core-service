package io.correcta

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.cloud.openfeign.EnableFeignClients
import org.springframework.context.annotation.EnableAspectJAutoProxy
import org.springframework.context.annotation.FullyQualifiedAnnotationBeanNameGenerator
import org.springframework.data.jpa.repository.config.EnableJpaRepositories

/**
 * Spring Boot entry point of core-service.
 *
 * One application for the identity, cohort, assessment, workspace and evaluation modules. Each module keeps its own
 * package under `io.correcta`. Beans get fully qualified names because the modules repeat class names
 * (`SecurityConfig`, `OutboxRelay`, `OutboxMessageRepository`, ...). Spring Data does not use the component scan
 * name generator, so [EnableJpaRepositories] sets it again. It stays on this class so test slices keep it. Flyway runs per module in [io.correcta.core.config.ModuleFlywayConfig],
 * so the Spring Boot auto-configuration is off.
 */
@SpringBootApplication(
  nameGenerator = FullyQualifiedAnnotationBeanNameGenerator::class,
  exclude = [FlywayAutoConfiguration::class],
)
@EnableJpaRepositories(
  basePackages = ["io.correcta"],
  nameGenerator = FullyQualifiedAnnotationBeanNameGenerator::class,
)
@ConfigurationPropertiesScan
@EnableAspectJAutoProxy
@EnableFeignClients(basePackages = ["io.correcta.identities.clients"])
class CoreServiceApplication

/** Starts core-service. */
fun main(args: Array<String>) {
  runApplication<CoreServiceApplication>(*args)
}