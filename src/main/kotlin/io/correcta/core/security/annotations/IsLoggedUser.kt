package io.correcta.core.security.annotations

/** Requires an authenticated profile. Requests without one get `401`. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class IsLoggedUser