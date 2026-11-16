import org.springframework.boot.gradle.tasks.bundling.BootBuildImage

plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.kotlin.spring)
  alias(libs.plugins.kotlin.jpa)
  alias(libs.plugins.kotlin.kapt)
  alias(libs.plugins.spring.boot)
  alias(libs.plugins.spring.dependency.management)
  alias(libs.plugins.spotless)
  alias(libs.plugins.hibernate.orm)
  jacoco
}

group = "io.correcta"
version = "0.0.1-SNAPSHOT"
description = "core-service"

java {
  toolchain {
    languageVersion = JavaLanguageVersion.of(17)
  }
}

configurations {
  compileOnly {
    extendsFrom(configurations.annotationProcessor.get())
  }
}

repositories {
  mavenCentral()
}

dependencies {
  implementation(libs.springdoc.openapi)
  implementation(libs.spring.boot.starter.actuator)
  implementation(libs.spring.boot.starter.amqp)
  implementation(libs.spring.boot.starter.aop)
  implementation(libs.spring.boot.starter.cache)
  implementation(libs.spring.boot.starter.data.jpa)
  implementation(libs.spring.boot.starter.data.redis)
  implementation(libs.spring.boot.starter.security)
  implementation(libs.spring.boot.starter.validation)
  implementation(libs.spring.boot.starter.web)
  implementation(libs.spring.boot.starter.websocket)
  implementation(libs.spring.cloud.starter.openfeign)
  implementation(libs.spring.kafka)
  implementation(libs.flyway.core)
  implementation(libs.flyway.database.postgresql)
  implementation(libs.jackson.module.kotlin)
  implementation(libs.kotlin.reflect)

  // identity module
  implementation(libs.jjwt.api)
  runtimeOnly(libs.jjwt.impl)
  runtimeOnly(libs.jjwt.jackson)
  implementation(libs.yauaa)

  developmentOnly(libs.spring.boot.devtools)

  runtimeOnly(libs.postgresql)

  kapt(libs.spring.boot.configuration.processor)

  testImplementation(libs.spring.boot.starter.test)
  testImplementation(libs.kotlin.test.junit5)
  testImplementation(libs.spring.security.test)
  testImplementation(libs.testcontainers.junit.jupiter)
  testImplementation(libs.testcontainers.postgresql)
  // identity tests use MockK; cohort, assessment, workspace and evaluation tests use Mockito.
  testImplementation(libs.mockk)
  testImplementation(libs.mockito.kotlin)
  testRuntimeOnly(libs.junit.platform.launcher)
  testRuntimeOnly(libs.h2)
}

dependencyManagement {
  imports {
    mavenBom(libs.spring.cloud.dependencies.get().toString())
  }
}

kotlin {
  compilerOptions {
    freeCompilerArgs.addAll("-Xjsr305=strict")
  }
}

kapt {
  keepJavacAnnotationProcessors = true
}

hibernate {
  enhancement {
    enableAssociationManagement = true
  }
}

allOpen {
  annotation("jakarta.persistence.Entity")
  annotation("jakarta.persistence.MappedSuperclass")
  annotation("jakarta.persistence.Embeddable")
}

tasks.withType<Test> {
  useJUnitPlatform()
}

tasks.test {
  finalizedBy(tasks.jacocoTestReport)
}

jacoco {
  toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
  dependsOn(tasks.test)
  reports {
    xml.required = true
    html.required = true
  }
}

// The modules that had a 100% line and branch gate as services keep it. Assessment and evaluation had none.
val fullyCoveredModules = listOf("io.correcta.core*", "io.correcta.identities*", "io.correcta.cohort*", "io.correcta.workspace*")

tasks.jacocoTestCoverageVerification {
  dependsOn(tasks.jacocoTestReport)
  violationRules {
    rule {
      element = "PACKAGE"
      includes = fullyCoveredModules
      limit {
        counter = "LINE"
        minimum = "1.0".toBigDecimal()
      }
      limit {
        counter = "BRANCH"
        minimum = "1.0".toBigDecimal()
      }
    }
  }
}

tasks.check {
  dependsOn(tasks.jacocoTestCoverageVerification)
}

tasks.withType<BootBuildImage> {
  environment.put("JAVA_TOOL_OPTIONS", "-Dhttps.protocols=TLSv1.2,TLSv1.3")
  environment.put("BP_PACKAGES", "ca-certificates")

  if (System.getProperty("os.arch") == "aarch64") {
    environment.put("BP_JVM_VERSION", "17")

    environment.put("BP_OCI_SOURCE", "")
    environment.put("BP_ENABLE_SBOM", "false")
    environment.put("BP_LOG_LEVEL", "DEBUG")
  }

  // GraalVM native image builds only.
  environment.put(
    "BP_NATIVE_IMAGE_BUILD_ARGUMENTS",
    "--enable-all-security-services --initialize-at-run-time=org.slf4j,ch.qos.logback,org.apache.logging --report-unsupported-elements-at-runtime",
  )

  if (System.getProperty("os.arch") == "aarch64") {
    imagePlatform.set("linux/arm64")
  }
}

val ktlintOverrides =
  mapOf(
    "ktlint_standard_no-wildcard-imports" to "disabled",
    "ktlint_standard_max-line-length" to "disabled",
    "ktlint_standard_backing-property-naming" to "disabled",
    "ktlint_standard_property-naming" to "disabled",
    "ktlint_standard_function-naming" to "disabled",
    "ktlint_standard_filename" to "disabled",
    "ktlint_standard_package-name" to "disabled",
  )

spotless {
  kotlin {
    target("src/**/*.kt")
    ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintOverrides)
  }

  kotlinGradle {
    target("*.gradle.kts")
    ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintOverrides)
  }
}

val installGitHooks by tasks.registering(Exec::class) {
  commandLine("git", "config", "core.hooksPath", ".githooks")
  isIgnoreExitValue = true
}

tasks.named("compileKotlin") {
  dependsOn(installGitHooks)
}