package io.correcta.identities.service

import io.correcta.core.exceptions.BadRequestException
import io.correcta.core.exceptions.ConflictException
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.pagination.PagedResponse
import io.correcta.core.pagination.PaginationExt.toPageRequest
import io.correcta.core.pagination.PaginationExt.toPagedResponse
import io.correcta.core.pagination.PaginationRequest
import io.correcta.identities.entities.InstitutionalProfileState
import io.correcta.identities.entities.Person
import io.correcta.identities.models.request.PersonFilterRequest
import io.correcta.identities.models.request.PersonReferenceRequest
import io.correcta.identities.models.request.UpdatePersonRequest
import io.correcta.identities.models.response.GetDetailedPersonResponse
import io.correcta.identities.models.response.GetPersonResponse
import io.correcta.identities.repositories.InstitutionalProfileRepository
import io.correcta.identities.repositories.PersonRepository
import io.correcta.identities.repositories.specifications.PersonSpecifications
import io.correcta.identities.utils.DocumentNumberExt.normalizeDocumentNumber
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Person management. */
@Service
class PersonService(
  val personRepository: PersonRepository,
  val institutionalProfileRepository: InstitutionalProfileRepository,

  val accountService: AccountService,
) {

  /** Returns a page of persons that match [filter]. Throws [BadRequestException] for a sort field that is not allowed. */
  @Transactional(readOnly = true)
  fun getAllPersons(filter: PersonFilterRequest, pagination: PaginationRequest): PagedResponse<GetPersonResponse> = personRepository
    .findAll(
      PersonSpecifications.fromFilter(filter),
      pagination.toPageRequest(SORTABLE_FIELDS),
    ).toPagedResponse(GetPersonResponse::fromPerson)

  /** Returns the person [personId] with its profiles. Throws [NotFoundException] when it does not exist. */
  @Transactional(readOnly = true)
  fun getPersonById(personId: String): GetDetailedPersonResponse = getDetailedPerson(requirePerson(personId))

  /** Creates a person. Throws [ConflictException] when the CPF is registered and [BadRequestException] when the legal name is blank. */
  @Transactional
  fun createPerson(request: PersonReferenceRequest): GetDetailedPersonResponse {
    val documentNumber = request.documentNumber.normalizeDocumentNumber()

    if (personRepository.existsByDocumentNumber(documentNumber)) {
      throw ConflictException("Já existe uma pessoa cadastrada com o documento informado.")
    }

    return getDetailedPerson(savePerson(request))
  }

  /** Updates the names of the person [personId]. An empty social name removes it. */
  @Transactional
  fun updatePerson(personId: String, request: UpdatePersonRequest): GetDetailedPersonResponse {
    val person = requirePerson(personId)

    request.legalName?.let { person.legalName = it.trim() }
    request.socialName?.let { person.socialName = it.trim().ifEmpty { null } }

    return getDetailedPerson(personRepository.save(person))
  }

  /** Deactivates the person [personId] and all of its non-inactive profiles. See [AccountService.revokeProfileAccess]. */
  @Transactional
  fun deactivatePerson(personId: String): GetDetailedPersonResponse {
    val person = requirePerson(personId)

    if (!person.active) {
      throw ConflictException("A pessoa já está inativa.")
    }

    institutionalProfileRepository
      .findAllByPersonIdOrderByCreatedAtAsc(personId)
      .filter { it.state != InstitutionalProfileState.INACTIVE }
      .forEach(accountService::revokeProfileAccess)

    person.active = false

    return getDetailedPerson(personRepository.save(person))
  }

  /** Reactivates the person [personId]. Its profiles stay inactive. */
  @Transactional
  fun reactivatePerson(personId: String): GetDetailedPersonResponse {
    val person = requirePerson(personId)

    if (person.active) {
      throw ConflictException("A pessoa já está ativa.")
    }

    person.active = true

    return getDetailedPerson(personRepository.save(person))
  }

  /** Returns the person with the CPF of [request], or creates it when missing. */
  @Transactional
  fun resolvePerson(request: PersonReferenceRequest): Person {
    val existingPerson = personRepository.findByDocumentNumber(request.documentNumber.normalizeDocumentNumber())

    if (existingPerson != null) {
      return existingPerson
    }

    return savePerson(request)
  }

  /** Returns [person] with its profiles, oldest first. */
  @Transactional(readOnly = true)
  fun getDetailedPerson(person: Person): GetDetailedPersonResponse {
    val institutionalProfiles = institutionalProfileRepository.findAllByPersonIdOrderByCreatedAtAsc(person.id!!)

    return GetDetailedPersonResponse.fromPerson(person, institutionalProfiles)
  }

  private fun requirePerson(personId: String): Person = personRepository.findById(personId).orElse(null)
    ?: throw NotFoundException("Pessoa não encontrada.")

  private fun savePerson(request: PersonReferenceRequest): Person {
    val legalName = request.legalName?.trim()?.takeIf { it.isNotEmpty() }
      ?: throw BadRequestException("O nome legal é obrigatório para cadastrar uma nova pessoa")

    return personRepository.save(
      Person(
        documentNumber = request.documentNumber.normalizeDocumentNumber(),
        legalName = legalName,
        socialName = request.socialName?.trim()?.ifEmpty { null },
      ),
    )
  }

  companion object {
    private val SORTABLE_FIELDS = setOf("createdAt", "updatedAt", "legalName", "documentNumber")
  }
}