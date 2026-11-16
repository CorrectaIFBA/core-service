package io.correcta.core.security.annotations

/** Requires the caller profile type to be one of [profileType] (`STAFF`, `FACULTY`, `STUDENT`). Other callers get `403`. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class IsProfileType(vararg val profileType: String)