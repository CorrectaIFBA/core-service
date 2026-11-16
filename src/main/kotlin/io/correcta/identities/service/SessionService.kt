package io.correcta.identities.service

import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.security.ScopeEvaluatorComponent
import io.correcta.identities.entities.AccountCredential
import io.correcta.identities.entities.AccountSession
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.models.request.ClientInfo
import io.correcta.identities.repositories.AccountRefreshTokenRepository
import io.correcta.identities.repositories.AccountSessionRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Account session lifecycle. */
@Service
class SessionService(
  val accountSessionRepository: AccountSessionRepository,
  val accountRefreshTokenRepository: AccountRefreshTokenRepository,
  val scopeEvaluator: ScopeEvaluatorComponent,
) {

  /** Opens a session of [SESSION_VALIDITY_DAYS] days for [credential] with the data of [clientInfo]. */
  fun createSession(credential: AccountCredential, clientInfo: ClientInfo): AccountSession {
    val now = Instant.now()

    return accountSessionRepository.save(
      AccountSession(
        accountCredential = credential,
        userAgent = clientInfo.userAgent,
        ipAddress = clientInfo.ipAddress,
        deviceType = clientInfo.deviceType,
        deviceName = clientInfo.deviceName,
        operatingSystem = clientInfo.operatingSystem,
        browser = clientInfo.browser,
        countryCode = clientInfo.countryCode,
        region = clientInfo.region,
        city = clientInfo.city,
        lastSeenAt = now,
        expiresAt = now.plus(SESSION_VALIDITY_DAYS, ChronoUnit.DAYS),
      ),
    )
  }

  /** Returns the session [sessionId]. Throws [UnauthorizedException] (401) when it is missing, revoked or expired. */
  fun getActiveSession(sessionId: String): AccountSession {
    val session = getSession(sessionId)

    if (session.revokedAt != null) {
      throw UnauthorizedException("A sessão foi revogada.")
    }

    if (!session.expiresAt.isAfter(Instant.now())) {
      throw UnauthorizedException("A sessão expirou.")
    }

    return session
  }

  /** Returns the active sessions of the authenticated profile. */
  fun getActiveSessionsForAuthenticatedAccount(): List<AccountSession> {
    val profileId = scopeEvaluator.authenticatedProfile().profileId

    return accountSessionRepository.findActiveSessionsByProfileId(profileId)
  }

  /** Revokes all active sessions of the authenticated profile. */
  fun revokeAllSessionsForAuthenticatedAccount() {
    val profileId = scopeEvaluator.authenticatedProfile().profileId

    for (session in accountSessionRepository.findActiveSessionsByProfileId(profileId)) {
      session.revoke("REQUESTED_BY_USER: $profileId")
      accountSessionRepository.save(session)
    }
  }

  /**
   * Revokes the session [sessionId]. Only its owner or a STAFF profile can revoke it.
   *
   * Someone else's session looks the same as a missing one: both throw [UnauthorizedException] (401).
   */
  fun revokeSessionById(sessionId: String) {
    val principal = scopeEvaluator.authenticatedProfile()
    val session = getSession(sessionId)

    val isSessionOwner = session.accountCredential.institutionalProfile.id == principal.profileId
    val isStaffProfile = principal.profileType == InstitutionalProfileType.STAFF.name

    if (!isSessionOwner && !isStaffProfile) {
      log.warn("Profile ${principal.profileId} tried to revoke session $sessionId, which belongs to another profile.")

      throw UnauthorizedException("A sessão não foi encontrada.")
    }

    session.revoke("REQUESTED_BY_USER: ${principal.profileId}")

    accountSessionRepository.save(session)
  }

  /** Revokes the active sessions of [profileId] and their refresh tokens. */
  fun revokeAllSessionsForProfile(profileId: String, reason: String) {
    val now = Instant.now()

    for (session in accountSessionRepository.findActiveSessionsByProfileId(profileId)) {
      session.revoke(reason)
      accountSessionRepository.save(session)

      accountRefreshTokenRepository.revokeAllBySessionId(sessionId = session.id!!, revokedAt = now)
    }
  }

  /** Revokes the session [sessionId]. Throws [UnauthorizedException] (401) when it does not exist. */
  fun revokeSession(sessionId: String, reason: String? = null) {
    val session = getSession(sessionId)

    session.revoke(reason)

    accountSessionRepository.save(session)
  }

  private fun getSession(sessionId: String): AccountSession = accountSessionRepository.findById(sessionId).orElseThrow {
    UnauthorizedException("A sessão não foi encontrada.")
  }

  companion object {
    private val log = LoggerFactory.getLogger(SessionService::class.java)

    private const val SESSION_VALIDITY_DAYS = 90L
  }
}