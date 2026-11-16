package io.correcta.identities.service

import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.exceptions.InternalServerErrorException
import io.correcta.core.exceptions.UnauthorizedException
import io.correcta.core.security.ProfilePrincipal
import io.correcta.core.security.ScopeEvaluatorComponent
import io.correcta.identities.entities.AccountActivation
import io.correcta.identities.entities.AccountCredential
import io.correcta.identities.entities.InstitutionalProfile
import io.correcta.identities.entities.InstitutionalProfileState
import io.correcta.identities.entities.InstitutionalProfileType
import io.correcta.identities.mailer.AccountActivationMailer
import io.correcta.identities.models.request.CreateCredentialRequest
import io.correcta.identities.models.request.CreatePasswordRequest
import io.correcta.identities.models.response.GetSelfAccountInfoResponse
import io.correcta.identities.repositories.AccountActivationRepository
import io.correcta.identities.repositories.AccountCredentialRepository
import io.correcta.identities.repositories.AccountSessionRepository
import io.correcta.identities.repositories.InstitutionalProfileRepository
import io.correcta.identities.security.components.providers.activation.models.ActivationRequestPrincipal
import io.correcta.identities.utils.HashExt.toSha256Hash
import io.correcta.identities.utils.TokenExt.generateSecureStatelessToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Account credential, activation and profile access operations. */
@Service
class AccountService(
  val accountActivationRepository: AccountActivationRepository,
  val accountCredentialRepository: AccountCredentialRepository,
  val accountSessionRepository: AccountSessionRepository,
  val institutionalProfileRepository: InstitutionalProfileRepository,
  val passwordEncoder: PasswordEncoder,
  val sessionService: SessionService,
  val accountActivationMailer: AccountActivationMailer,
  val scopeEvaluator: ScopeEvaluatorComponent,
) {

  /** Returns the account data of the authenticated session. Throws [UnauthorizedException] when the session is revoked or expired. */
  @Transactional(readOnly = true)
  fun getSelfAccountInfo(): GetSelfAccountInfoResponse {
    val principal = scopeEvaluator.authenticatedProfile()
    val session = accountSessionRepository.findById(principal.requireSessionId()).orElse(null)
      ?: throw InternalServerErrorException("Sessão não encontrada para esta solicitação. Por favor, contate a gerência de registros acadêmicos.")

    // The local proxy and forward auth resolve identity through this endpoint, so revoked sessions must fail here.
    if (!session.active) {
      throw UnauthorizedException("A sessão foi encerrada. Por favor, faça login novamente.")
    }

    return GetSelfAccountInfoResponse.fromSession(session)
  }

  /** Throws [ConflictException] (409) when the login of [request] is already in use. */
  @Transactional(readOnly = true)
  fun assertLoginAvailable(request: CreateCredentialRequest) {
    if (accountCredentialRepository.findByLogin(request.login) != null) {
      throw ConflictException("O login '${request.login}' já está em uso. Por favor, escolha outro login.")
    }
  }

  /** Creates the credential of [institutionalProfile] and sends its activation e-mail. */
  @Transactional
  fun createAccountCredential(request: CreateCredentialRequest, institutionalProfile: InstitutionalProfile) {
    val accountCredential = accountCredentialRepository.save(
      AccountCredential(
        login = request.login,
        institutionalProfile = institutionalProfile,
      ),
    )

    institutionalProfile.accountCredential = accountCredential

    sendNewAccountActivation(institutionalProfile, accountCredential)
  }

  /** Consumes the pending activations of a PENDING profile and sends a new activation e-mail. Throws [ConflictException] for other states. */
  @Transactional
  fun resendAccountActivation(institutionalProfile: InstitutionalProfile) {
    if (institutionalProfile.state == InstitutionalProfileState.ACTIVE) {
      throw ConflictException("O perfil institucional já foi ativado.")
    }

    if (institutionalProfile.state == InstitutionalProfileState.INACTIVE) {
      throw ConflictException("O perfil institucional está inativo.")
    }

    val accountCredential = getAccountCredential(institutionalProfile)

    accountActivationRepository.markAllAsConsumedByAccountCredentialId(accountCredential.id!!, Instant.now())

    sendNewAccountActivation(institutionalProfile, accountCredential)
  }

  /**
   * Deactivates [institutionalProfile], consumes its activations and revokes its sessions.
   *
   * The authenticated profile and the last active STAFF profile cannot be deactivated.
   */
  @Transactional
  fun revokeProfileAccess(institutionalProfile: InstitutionalProfile) {
    val principal = scopeEvaluator.authenticatedProfile()

    assertProfileCanBeDeactivated(institutionalProfile, principal)

    institutionalProfile.state = InstitutionalProfileState.INACTIVE
    institutionalProfile.active = false

    institutionalProfileRepository.save(institutionalProfile)

    accountActivationRepository.markAllAsConsumedByAccountCredentialId(
      getAccountCredential(institutionalProfile).id!!,
      Instant.now(),
    )

    sessionService.revokeAllSessionsForProfile(
      profileId = institutionalProfile.id!!,
      reason = "PROFILE_DEACTIVATED_BY: ${principal.profileId}",
    )
  }

  /** Reactivates an INACTIVE profile: ACTIVE when the credential has a password, otherwise PENDING. */
  @Transactional
  fun restoreProfileAccess(institutionalProfile: InstitutionalProfile) {
    if (institutionalProfile.state != InstitutionalProfileState.INACTIVE) {
      throw ConflictException("O perfil institucional não está inativo.")
    }

    val accountCredential = getAccountCredential(institutionalProfile)

    institutionalProfile.state = if (accountCredential.password != null) InstitutionalProfileState.ACTIVE else InstitutionalProfileState.PENDING
    institutionalProfile.active = true

    institutionalProfileRepository.save(institutionalProfile)
  }

  /** Sets the password of the credential of the current activation request, activates the profile and consumes the activation. */
  @Transactional
  fun createAccountPassword(request: CreatePasswordRequest) {
    val authentication = SecurityContextHolder.getContext().authentication
    val principal = authentication.principal as? ActivationRequestPrincipal
      ?: throw InternalServerErrorException("Falha ao recuperar o principal da autenticação")

    val accountCredential = accountCredentialRepository.findById(principal.credentialId).orElse(null)
      ?: throw InternalServerErrorException("Credencial não encontrada para esta solicitação. Por favor, contate a gerência de registros acadêmicos.")
    val institutionalProfile = accountCredential.institutionalProfile

    accountCredential.password = passwordEncoder.encode(request.password)

    institutionalProfile.state = InstitutionalProfileState.ACTIVE

    accountActivationRepository.markAsConsumed(principal.activationId, Instant.now())
    accountCredentialRepository.save(accountCredential)
    institutionalProfileRepository.save(institutionalProfile)
  }

  /** True when no STAFF profile exists. */
  @Transactional(readOnly = true)
  fun hasNoStaffProfile(): Boolean = institutionalProfileRepository.countByType(InstitutionalProfileType.STAFF) == 0L

  /** Finds the activation of the raw [token]. Throws [UnauthorizedException] (401) when it is unknown. */
  @Transactional
  fun getActivationByToken(token: String): AccountActivation = accountActivationRepository.findByTokenHash(token.toSha256Hash())
    ?: throw UnauthorizedException("Ativação não encontrada para este token. Por favor, contate a gerência de registros acadêmicos.")

  private fun sendNewAccountActivation(institutionalProfile: InstitutionalProfile, accountCredential: AccountCredential) {
    val token = generateSecureStatelessToken()

    val accountActivation = accountActivationRepository.save(
      AccountActivation(
        tokenHash = token.toSha256Hash(),
        accountCredential = accountCredential,
        expiresAt = Instant.now().plus(ACTIVATION_VALIDITY_DAYS, ChronoUnit.DAYS),
      ),
    )

    accountActivationMailer.sendAccountActivationEmail(
      profile = institutionalProfile,
      activation = accountActivation,
      token = token,
    )
  }

  private fun assertProfileCanBeDeactivated(institutionalProfile: InstitutionalProfile, principal: ProfilePrincipal) {
    if (institutionalProfile.state == InstitutionalProfileState.INACTIVE) {
      throw ConflictException("O perfil institucional já está inativo.")
    }

    if (institutionalProfile.id == principal.profileId) {
      throw BadRequestException("Você não pode desativar o seu próprio perfil institucional.")
    }

    val isActiveStaffProfile = institutionalProfile.type == InstitutionalProfileType.STAFF &&
      institutionalProfile.state == InstitutionalProfileState.ACTIVE

    if (isActiveStaffProfile && countActiveStaffProfiles() <= 1) {
      throw ConflictException("Não é possível desativar o último perfil institucional do tipo STAFF ativo.")
    }
  }

  private fun countActiveStaffProfiles(): Long = institutionalProfileRepository.countByTypeAndState(InstitutionalProfileType.STAFF, InstitutionalProfileState.ACTIVE)

  private fun getAccountCredential(institutionalProfile: InstitutionalProfile): AccountCredential = institutionalProfile.accountCredential
    ?: throw InternalServerErrorException("Credencial não encontrada para este perfil institucional. Por favor, contate a gerência de registros acadêmicos.")

  companion object {
    private const val ACTIVATION_VALIDITY_DAYS = 7L
  }
}