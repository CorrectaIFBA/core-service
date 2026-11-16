package io.correcta.core.config

import org.springframework.context.annotation.Configuration
import org.springframework.data.jpa.repository.config.EnableJpaAuditing

/** Enables JPA auditing for the `@CreatedDate` and `@LastModifiedDate` fields of every module. */
@Configuration
@EnableJpaAuditing
class JpaConfig