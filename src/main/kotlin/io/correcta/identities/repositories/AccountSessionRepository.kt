package io.correcta.identities.repositories

import io.correcta.identities.entities.AccountSession
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/** Persistence of [AccountSession]. */
@Repository
interface AccountSessionRepository : JpaRepository<AccountSession, String> {

  /** Tells if the session [id] exists and is neither revoked nor expired. */
  @Query(
    "SELECT COUNT(s) > 0 FROM AccountSession s " +
      "WHERE s.id = :id " +
      "AND s.revokedAt IS NULL " +
      "AND s.expiresAt > CURRENT_TIMESTAMP",
  )
  fun existsActiveById(@Param("id") id: String): Boolean

  /** Returns the non-revoked, non-expired sessions of an institutional profile. */
  @Query(
    "SELECT s FROM AccountSession s " +
      "WHERE s.accountCredential.institutionalProfile.id = :profileId " +
      "AND s.revokedAt IS NULL " +
      "AND s.expiresAt > CURRENT_TIMESTAMP",
  )
  fun findActiveSessionsByProfileId(@Param("profileId") profileId: String): List<AccountSession>
}