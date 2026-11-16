package io.correcta.identities.service

import io.correcta.core.exceptions.InternalServerErrorException
import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.security.ProfilePrincipal
import io.correcta.identities.entities.AccountCredential
import io.correcta.identities.entities.AccountSession
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.models.request.ClientInfo
import io.correcta.identities.repositories.AccountRefreshTokenRepository
import io.correcta.identities.repositories.AccountSessionRepository
import org.slf4j.LoggerFactory
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Service
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Account session lifecycle. */
@Service
class SessionService(
  private val accountSessionRepository: AccountSessionRepository,
  private val accountRefreshTokenRepository: AccountRefreshTokenRepository,
) {

  /** Opens a 90-day session for [credential] with the data of [clientInfo]. */
  fun createNewSession(
    credential: AccountCredential,
    clientInfo: ClientInfo,
  ): AccountSession {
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
        expiresAt = now.plus(90, ChronoUnit.DAYS),
      ),
    )
  }

  /** Returns the session [sessionId]. Throws [UnauthorizedException] when it is missing, revoked or expired. */
  fun requireActiveSession(sessionId: String): AccountSession {
    val session = accountSessionRepository
      .findById(sessionId)
      .orElseThrow {
        UnauthorizedException("A sessão não foi encontrada.")
      }

    val now = Instant.now()

    if (session.revokedAt != null) {
      throw UnauthorizedException("A sessão foi revogada.")
    }

    if (!session.expiresAt.isAfter(now)) {
      throw UnauthorizedException("A sessão expirou.")
    }

    return session
  }

  /** Returns the active sessions of the authenticated profile. */
  fun getActiveSessionsForAuthenticatedAccount(): List<AccountSession> {
    val authenticatedAccount = getAuthenticatedProfile()

    return accountSessionRepository.findActiveSessionsByProfileId(authenticatedAccount.profileId)
  }

  /** Revokes all active sessions of the authenticated profile. */
  fun revokeAllSessionsForAuthenticatedAccount() {
    val authenticatedAccount = getAuthenticatedProfile()

    val sessions = accountSessionRepository.findActiveSessionsByProfileId(authenticatedAccount.profileId)

    sessions.forEach { session ->
      session.revoke("REQUESTED_BY_USER: ${authenticatedAccount.profileId}")
      accountSessionRepository.save(session)
    }
  }

  /**
   * Revokes the session [sessionId]. Only its owner or a STAFF profile can revoke it.
   *
   * Throws [UnauthorizedException] when the session does not exist or belongs to another profile.
   */
  fun revokeSessionById(sessionId: String) {
    val authenticatedAccount = getAuthenticatedProfile()

    val session = accountSessionRepository
      .findById(sessionId)
      .orElseThrow {
        UnauthorizedException("A sessão não foi encontrada.")
      }

    val isResourceOwner = session.accountCredential.institutionalProfile.id == authenticatedAccount.profileId
    val isStaffAccount = authenticatedAccount.profileType == InstitutionalProfileType.STAFF.name

    if (!isResourceOwner && !isStaffAccount) {
      log.warn("The authenticated user ${authenticatedAccount.profileId} tried to delete a session that does not belong to them: $sessionId")

      throw UnauthorizedException("A sessão não foi encontrada.")
    }

    session.revoke("REQUESTED_BY_USER: ${authenticatedAccount.profileId}")

    accountSessionRepository.save(session)
  }

  /** Revokes the active sessions of [profileId] and their refresh tokens. */
  fun revokeAllSessionsForProfile(profileId: String, reason: String) {
    val now = Instant.now()

    accountSessionRepository.findActiveSessionsByProfileId(profileId).forEach { session ->
      session.revoke(reason)
      accountSessionRepository.save(session)

      accountRefreshTokenRepository.revokeAllBySessionId(
        sessionId = session.id!!,
        revokedAt = now,
      )
    }
  }

  /** Revokes the session [sessionId]. Throws [UnauthorizedException] when it does not exist. */
  fun revokeSession(
    sessionId: String,
    reason: String? = null,
  ) {
    val session = accountSessionRepository
      .findById(sessionId)
      .orElseThrow {
        UnauthorizedException("A sessão não foi encontrada.")
      }

    session.revokedAt = Instant.now()
    session.revocationReason = reason

    accountSessionRepository.save(session)
  }

  private fun getAuthenticatedProfile(): ProfilePrincipal {
    val authentication = SecurityContextHolder.getContext().authentication
    val principal = authentication.principal as? ProfilePrincipal
      ?: throw InternalServerErrorException("Falha ao recuperar o principal da autenticação")

    return principal
  }

  companion object {
    private val log = LoggerFactory.getLogger(SessionService::class.java)
  }
}