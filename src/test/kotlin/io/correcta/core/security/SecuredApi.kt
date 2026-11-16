package io.correcta.core.security

import io.correcta.core.security.annotations.IsLoggedUser
import io.correcta.core.security.annotations.IsProfileType

interface SecuredApi {
  @IsLoggedUser
  @IsProfileType("STUDENT")
  fun secured(id: String)

  @IsLoggedUser
  @IsProfileType("STUDENT", "FACULTY")
  fun shared(id: String)

  fun open(id: String)
}