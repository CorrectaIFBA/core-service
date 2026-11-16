package io.correcta.core.security

class SecuredApiImpl : SecuredApi {
  override fun secured(id: String) = Unit

  override fun shared(id: String) = Unit

  override fun open(id: String) = Unit
}