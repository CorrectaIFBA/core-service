package io.correcta.assessment

import io.correcta.assessment.api.AssessmentApi
import io.correcta.assessment.api.messaging.SessionMessaging
import io.correcta.assessment.service.AssessmentSessionService
import io.correcta.assessment.support.anyValue
import io.correcta.assessment.support.eqValue
import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.cohort.api.CohortRosterEntryView
import io.correcta.core.exceptions.NotFoundException
import io.correcta.core.outbox.OutboxMessageRepository
import io.correcta.core.security.IdentityHeaders
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import java.time.Clock
import java.time.Duration
import java.time.Instant

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class AssessmentSessionTests(
  @Autowired val mockMvc: MockMvc,
  @Autowired val assessmentSessionService: AssessmentSessionService,
  @Autowired val outboxMessageRepository: OutboxMessageRepository,
  @Autowired val assessmentApi: AssessmentApi,
) {

  @MockitoBean
  lateinit var cohortMembershipApi: CohortMembershipApi

  @MockitoBean
  lateinit var clock: Clock

  private var now: Instant = Instant.parse("2030-03-10T13:00:00Z")

  @BeforeEach
  fun mockMembershipsAndClock() {
    `when`(cohortMembershipApi.findCurrentMembership("cohort-1", "faculty-a"))
      .thenReturn(CohortMembershipView("cohort-1", "ACTIVE", "faculty-a", "FACULTY"))
    listOf("student-a", "student-b").forEach {
      `when`(cohortMembershipApi.findCurrentMembership("cohort-1", it))
        .thenReturn(CohortMembershipView("cohort-1", "ACTIVE", it, "STUDENT"))
    }
    `when`(clock.instant()).thenAnswer { now }
  }

  @Test
  fun `starting opens the questions, resuming answers the same session and faculty never start`() {
    val assessmentId = publishedAssessment()

    getQuestions(assessmentId).andExpect { status { isForbidden() } }

    val sessionId = idOf(
      start(assessmentId).andExpect {
        status { isCreated() }
        jsonPath("$.state") { value("IN_PROGRESS") }
        jsonPath("$.expiresAt") { doesNotExist() }
      },
    )

    getQuestions(assessmentId).andExpect { status { isOk() } }

    start(assessmentId).andExpect {
      status { isOk() }
      jsonPath("$.id") { value(sessionId) }
    }

    start(assessmentId, profileId = "faculty-a").andExpect { status { isForbidden() } }

    getAssessment(assessmentId).andExpect {
      jsonPath("$.mySession.id") { value(sessionId) }
      jsonPath("$.mySession.state") { value("IN_PROGRESS") }
    }
    getAssessment(assessmentId, profileId = "faculty-a").andExpect { jsonPath("$.mySession") { doesNotExist() } }
  }

  @Test
  fun `the time limit runs from the start and ends the session`() {
    val assessmentId = publishedAssessment(parameters = """{"maximumTimeAllowed": 30}""")

    start(assessmentId).andExpect { jsonPath("$.expiresAt") { value("2030-03-10T13:30:00Z") } }

    now = now.plus(Duration.ofMinutes(31))

    heartbeat(assessmentId).andExpect {
      status { isOk() }
      jsonPath("$.state") { value("EXPIRED") }
      jsonPath("$.finishedAt") { value("2030-03-10T13:30:00Z") }
    }
    // A late delivery does not turn an expired session into a submitted one.
    deliver(assessmentId)
    heartbeat(assessmentId).andExpect { jsonPath("$.state") { value("EXPIRED") } }
    start(assessmentId).andExpect { status { isConflict() } }
  }

  @Test
  fun `students cannot finish their session through the API`() {
    val assessmentId = publishedAssessment()
    start(assessmentId)

    mockMvc.post("/api/v1/assessments/$assessmentId/sessions/me/submit") { header(IdentityHeaders.PROFILE_ID, "student-a") }
      .andExpect { status { is4xxClientError() } }
    heartbeat(assessmentId).andExpect { jsonPath("$.state") { value("IN_PROGRESS") } }
  }

  @Test
  fun `delivery from workspace-service submits once and announces nothing back`() {
    val assessmentId = publishedAssessment()
    start(assessmentId)
    val before = endedMessages(assessmentId).size

    deliver(assessmentId)
    deliver(assessmentId)

    heartbeat(assessmentId).andExpect { jsonPath("$.state") { value("SUBMITTED") } }
    assertEquals(before, endedMessages(assessmentId).size)
  }

  @Test
  fun `every other end asks workspace-service to submit the drafts`() {
    val assessmentId = publishedAssessment(parameters = """{"maximumTimeAllowed": 30}""")
    start(assessmentId)
    val sessionId = idOf(start(assessmentId, profileId = "student-b"))

    facultyAction(assessmentId, sessionId, "close").andExpect { status { isOk() } }
    now = now.plus(Duration.ofMinutes(31))
    heartbeat(assessmentId).andExpect { jsonPath("$.state") { value("EXPIRED") } }

    val reasons = endedMessages(assessmentId).map { it.payload }
    assertEquals(2, reasons.size)
    assertTrue(reasons.any { "\"reason\":\"CLOSED_BY_FACULTY\"" in it && "student-b" in it })
    assertTrue(reasons.any { "\"reason\":\"EXPIRED\"" in it && "student-a" in it })
  }

  @Test
  fun `without late submissions the due date closes the assessment`() {
    val assessmentId = publishedAssessment(
      dueDate = "2030-03-10T14:00:00Z",
      parameters = """{"maximumTimeAllowed": 120}""",
    )

    start(assessmentId).andExpect { jsonPath("$.expiresAt") { value("2030-03-10T14:00:00Z") } }

    now = Instant.parse("2030-03-10T14:00:01Z")
    start(assessmentId, profileId = "student-b").andExpect { status { isConflict() } }

    val lateAssessmentId = publishedAssessment(
      dueDate = "2030-03-10T14:00:00Z",
      parameters = """{"canBeSubmittedAfterDueDate": true}""",
    )

    start(lateAssessmentId, profileId = "student-b").andExpect {
      status { isCreated() }
      jsonPath("$.late") { value(true) }
    }
  }

  @Test
  fun `compilation errors while coding are a parameter, on unless turned off`() {
    createAssessment().andExpect { jsonPath("$.parameters.showCompilationErrors") { value(true) } }

    val assessmentId = idOf(createAssessment(parameters = """{"showCompilationErrors": false}"""))
    getAssessment(assessmentId, profileId = "faculty-a").andExpect { jsonPath("$.parameters.showCompilationErrors") { value(false) } }

    changeParameters(assessmentId, """{"showCompilationErrors": true}""").andExpect {
      jsonPath("$.parameters.showCompilationErrors") { value(true) }
    }
  }

  @Test
  fun `heartbeats sum the time the page was open`() {
    val assessmentId = publishedAssessment()

    start(assessmentId)
    now = now.plusSeconds(30)
    heartbeat(assessmentId)
    now = now.plusSeconds(30)
    heartbeat(assessmentId)
    now = now.plusSeconds(300)
    heartbeat(assessmentId).andExpect {
      jsonPath("$.state") { value("IN_PROGRESS") }
      jsonPath("$.openSeconds") { value(60) }
    }
  }

  @Test
  fun `archiving finishes running sessions`() {
    val assessmentId = publishedAssessment()
    start(assessmentId)
    start(assessmentId, profileId = "student-b")
    deliver(assessmentId, profileId = "student-b")

    mockMvc.post("/api/v1/assessments/$assessmentId/archive") { header(IdentityHeaders.PROFILE_ID, "faculty-a") }
      .andExpect { status { isOk() } }

    mockMvc.get("/api/v1/assessments/$assessmentId/sessions/summary") { header(IdentityHeaders.PROFILE_ID, "faculty-a") }
      .andExpect {
        jsonPath("$.EXPIRED") { value(1) }
        jsonPath("$.SUBMITTED") { value(1) }
        jsonPath("$.IN_PROGRESS") { value(0) }
      }
  }

  @Test
  fun `faculty extend, close and reopen sessions`() {
    val assessmentId = publishedAssessment(parameters = """{"maximumTimeAllowed": 30}""")
    val sessionId = idOf(start(assessmentId))

    facultyAction(assessmentId, sessionId, "extend", """{"extraMinutes": 10, "reason": "Queda de energia"}""").andExpect {
      jsonPath("$.expiresAt") { value("2030-03-10T13:40:00Z") }
    }
    facultyAction(assessmentId, sessionId, "close").andExpect { jsonPath("$.state") { value("SUBMITTED") } }
    facultyAction(assessmentId, sessionId, "extend", """{"extraMinutes": 10}""").andExpect { status { isConflict() } }

    now = now.plus(Duration.ofHours(1))
    facultyAction(assessmentId, sessionId, "reopen", """{"extraMinutes": 15}""").andExpect {
      jsonPath("$.state") { value("IN_PROGRESS") }
      jsonPath("$.expiresAt") { value("2030-03-10T14:15:00Z") }
    }

    facultyAction(assessmentId, sessionId, "close", profileId = "student-a").andExpect { status { isForbidden() } }
    mockMvc.get("/api/v1/assessments/$assessmentId/sessions") { header(IdentityHeaders.PROFILE_ID, "student-a") }
      .andExpect { status { isForbidden() } }
  }

  @Test
  fun `after students start, questions stay and a new maximum grade rescales the grades`() {
    val assessmentId = idOf(createAssessment())
    val questionId = idOf(createQuestion(assessmentId))
    createQuestion(assessmentId, title = "Produto")
    publish(assessmentId)

    start(assessmentId)

    mockMvc.delete("/api/v1/assessments/$assessmentId/questions/$questionId") { header(IdentityHeaders.PROFILE_ID, "faculty-a") }
      .andExpect { status { isConflict() } }

    mockMvc.post("/api/v1/assessments/$assessmentId/questions/$questionId/results/students/student-a/grade") {
      header(IdentityHeaders.PROFILE_ID, "faculty-a")
      header(IdentityHeaders.PROFILE_TYPE, "FACULTY")
      contentType = MediaType.APPLICATION_JSON
      content = """{"score": 2, "comment": "Bom."}"""
    }.andExpect { status { isOk() } }

    editQuestion(assessmentId, questionId, maximumGrade = "5").andExpect { status { isOk() } }

    mockMvc.get("/api/v1/assessments/$assessmentId/students/student-a/results") {
      header(IdentityHeaders.PROFILE_ID, "student-a")
      header(IdentityHeaders.PROFILE_TYPE, "STUDENT")
    }
      .andExpect {
        status { isOk() }
        jsonPath("$[0].score") { value(4.0) }
        jsonPath("$[0].comment") { value("Bom.") }
      }
    // The activity grade is the mean of its questions; the ungraded one counts as 0.
    getAssessment(assessmentId).andExpect { jsonPath("$.score") { value(2.0) } }

    mockMvc.get("/api/v1/assessments/$assessmentId/students/student-a/results/logs") {
      header(IdentityHeaders.PROFILE_ID, "faculty-a")
      header(IdentityHeaders.PROFILE_TYPE, "FACULTY")
    }
      .andExpect { jsonPath("$.length()") { value(2) } }
  }

  @Test
  fun `workspace-service learns whether the student may submit`() {
    val assessmentId = publishedAssessment(parameters = """{"maximumTimeAllowed": 30}""")
    start(assessmentId)

    assertTrue(submissionStatus(assessmentId).acceptsSubmissions)

    now = Instant.parse("2030-03-10T13:30:03Z")
    submissionStatus(assessmentId).let {
      assertEquals("EXPIRED", it.state)
      assertTrue(it.acceptsSubmissions)
    }

    now = Instant.parse("2030-03-10T13:30:10Z")
    assertFalse(submissionStatus(assessmentId).acceptsSubmissions)

    assertThrows<NotFoundException> { assessmentApi.getSessionSubmissionStatus(assessmentId, "student-b") }
  }

  @Test
  fun `the roster splits finished sessions from open ones and searches, sorts and pages by name`() {
    `when`(cohortMembershipApi.findRoster(eqValue("cohort-1"), anyValue())).thenReturn(
      listOf(
        CohortRosterEntryView("student-a", "Ana Júlia", "STUDENT", true),
        CohortRosterEntryView("student-b", "Bruno", "STUDENT", true),
        CohortRosterEntryView("student-c", "Caio", "STUDENT", true),
      ),
    )
    val assessmentId = publishedAssessment()
    val sessionId = idOf(start(assessmentId, "student-a"))

    now = now.plusSeconds(120)
    start(assessmentId, "student-b")
    deliver(assessmentId, "student-a")
    facultyAction(assessmentId, sessionId, "reopen", """{"extraMinutes": 5}""").andExpect { status { isOk() } }
    now = now.plusSeconds(60)
    deliver(assessmentId, "student-a")

    roster(assessmentId, "FINISHED").andExpect {
      status { isOk() }
      jsonPath("$.totalElements") { value(1) }
      jsonPath("$.content[0].displayName") { value("Ana Júlia") }
      jsonPath("$.content[0].attempt") { value(2) }
      jsonPath("$.content[0].elapsedSeconds") { value(180) }
      jsonPath("$.content[0].session.state") { value("SUBMITTED") }
    }

    roster(assessmentId, "OPEN", "sortBy=elapsedSeconds&sortDirection=desc").andExpect {
      status { isOk() }
      jsonPath("$.totalElements") { value(2) }
      jsonPath("$.content[0].displayName") { value("Bruno") }
      jsonPath("$.content[0].elapsedSeconds") { value(60) }
      jsonPath("$.content[1].displayName") { value("Caio") }
      jsonPath("$.content[1].session") { doesNotExist() }
      jsonPath("$.content[1].attempt") { value(0) }
    }

    roster(assessmentId, "FINISHED", "search=JULIA").andExpect { jsonPath("$.totalElements") { value(1) } }
    roster(assessmentId, "OPEN", "size=1&page=1&sortBy=name&sortDirection=asc").andExpect {
      jsonPath("$.totalPages") { value(2) }
      jsonPath("$.content[0].displayName") { value("Caio") }
    }
    roster(assessmentId, "OPEN", "sortBy=title").andExpect { status { isBadRequest() } }
    mockMvc.get("/api/v1/assessments/$assessmentId/sessions/roster") {
      header(IdentityHeaders.PROFILE_ID, "student-a")
    }.andExpect { status { isForbidden() } }
  }

  private fun roster(assessmentId: String, group: String, query: String = ""): ResultActionsDsl = mockMvc.get("/api/v1/assessments/$assessmentId/sessions/roster?group=$group&$query") { header(IdentityHeaders.PROFILE_ID, "faculty-a") }

  private fun publishedAssessment(dueDate: String? = null, parameters: String? = null): String {
    val assessmentId = idOf(createAssessment(dueDate, parameters))
    createQuestion(assessmentId)
    publish(assessmentId).andExpect { status { isOk() } }

    return assessmentId
  }

  private fun createAssessment(dueDate: String? = null, parameters: String? = null): ResultActionsDsl {
    val dueDateField = dueDate?.let { """"dueDate": "$it",""" } ?: ""
    val parametersField = parameters?.let { """"parameters": $it,""" } ?: ""

    return mockMvc.post("/api/v1/assessments") {
      header(IdentityHeaders.PROFILE_ID, "faculty-a")
      contentType = MediaType.APPLICATION_JSON
      content = """{$dueDateField $parametersField "title": "Prova ${System.nanoTime()}", "cohortId": "cohort-1"}"""
    }
  }

  private fun createQuestion(assessmentId: String, title: String = "Soma"): ResultActionsDsl = mockMvc.post("/api/v1/assessments/$assessmentId/questions") {
    header(IdentityHeaders.PROFILE_ID, "faculty-a")
    contentType = MediaType.APPLICATION_JSON
    content = """{"title": "$title", "statement": "Some dois números.", "codeDrafts": [{"language": "C", "code": ""}], "maximumGrade": 2.5}"""
  }

  private fun editQuestion(assessmentId: String, questionId: String, maximumGrade: String): ResultActionsDsl = mockMvc.post("/api/v1/assessments/$assessmentId/questions/$questionId/edit") {
    header(IdentityHeaders.PROFILE_ID, "faculty-a")
    contentType = MediaType.APPLICATION_JSON
    content = """{"position": 0, "title": "Soma", "statement": "Some três números.", "codeDrafts": [{"language": "C", "code": ""}], "maximumGrade": $maximumGrade}"""
  }

  private fun publish(assessmentId: String): ResultActionsDsl = mockMvc.post("/api/v1/assessments/$assessmentId/publish") { header(IdentityHeaders.PROFILE_ID, "faculty-a") }

  private fun changeParameters(assessmentId: String, body: String): ResultActionsDsl = mockMvc.patch("/api/v1/assessments/$assessmentId/parameters") {
    header(IdentityHeaders.PROFILE_ID, "faculty-a")
    contentType = MediaType.APPLICATION_JSON
    content = body
  }

  private fun getAssessment(assessmentId: String, profileId: String = "student-a"): ResultActionsDsl = mockMvc.get("/api/v1/assessments/$assessmentId") { header(IdentityHeaders.PROFILE_ID, profileId) }

  private fun getQuestions(assessmentId: String): ResultActionsDsl = mockMvc.get("/api/v1/assessments/$assessmentId/questions") { header(IdentityHeaders.PROFILE_ID, "student-a") }

  private fun start(assessmentId: String, profileId: String = "student-a"): ResultActionsDsl = mockMvc.post("/api/v1/assessments/$assessmentId/sessions/me/start") { header(IdentityHeaders.PROFILE_ID, profileId) }

  private fun heartbeat(assessmentId: String): ResultActionsDsl = mockMvc.post("/api/v1/assessments/$assessmentId/sessions/me/heartbeat") { header(IdentityHeaders.PROFILE_ID, "student-a") }

  /* What workspace-service's session.delivered message does. */
  private fun deliver(assessmentId: String, profileId: String = "student-a") {
    assessmentSessionService.deliverSession(assessmentId, profileId, now)
  }

  private fun endedMessages(assessmentId: String) = outboxMessageRepository.findAll().filter {
    it.routingKey == SessionMessaging.SESSION_ENDED_KEY && "\"assessmentId\":\"$assessmentId\"" in it.payload
  }

  private fun facultyAction(
    assessmentId: String,
    sessionId: String,
    action: String,
    body: String? = null,
    profileId: String = "faculty-a",
  ): ResultActionsDsl = mockMvc.post("/api/v1/assessments/$assessmentId/sessions/$sessionId/$action") {
    header(IdentityHeaders.PROFILE_ID, profileId)
    body?.let {
      contentType = MediaType.APPLICATION_JSON
      content = it
    }
  }

  private fun submissionStatus(assessmentId: String) = assessmentApi.getSessionSubmissionStatus(assessmentId, "student-a")

  private fun idOf(result: ResultActionsDsl): String = result.andReturn().response.contentAsString.let { Regex("\"id\":\"([^\"]+)\"").find(it)!!.groupValues[1] }
}