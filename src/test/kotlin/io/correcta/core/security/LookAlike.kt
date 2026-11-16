package io.correcta.core.security

/** Same method name as [SecuredApi.secured] but another signature, so it must not match. */
class LookAlike {
  fun secured(id: Int) = Unit
}