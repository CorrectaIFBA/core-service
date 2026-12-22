package io.correcta.assessment

import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.core.support.asProfile
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class AuthorizationTests(
  @Autowired val mockMvc: MockMvc,
) {

  @MockitoBean
  lateinit var cohortMembershipApi: CohortMembershipApi

  @Test
  fun `rejects requests without authentication`() {
    mockMvc.get("/assessments").andExpect { status { isUnauthorized() } }
  }

  @Test
  fun `scopes assessments to the profile of the caller`() {
    // profile-a teaches cohort-1; profile-b is not a member, so the cohort service knows nothing of it.
    `when`(cohortMembershipApi.findCurrentMembership("cohort-1", "profile-a"))
      .thenReturn(CohortMembershipView("cohort-1", "ACTIVE", "profile-a", "FACULTY"))

    val assessmentId = mockMvc.post("/assessments") {
      asProfile("profile-a")
      contentType = MediaType.APPLICATION_JSON
      content = """{"title": "Lista 1", "cohortId": "cohort-1"}"""
    }.andExpect {
      status { isCreated() }
      jsonPath("$.ownerProfileId") { value("profile-a") }
    }.andReturn().response.contentAsString.let { Regex("\"id\":\"([^\"]+)\"").find(it)!!.groupValues[1] }

    mockMvc.get("/assessments/$assessmentId") {
      asProfile("profile-a")
    }.andExpect { status { isOk() } }

    mockMvc.get("/assessments/$assessmentId") {
      asProfile("profile-b")
    }.andExpect { status { isForbidden() } }

    // Assessments are archived, not deleted.
    mockMvc.post("/assessments/$assessmentId/archive") {
      asProfile("profile-b")
    }.andExpect { status { isForbidden() } }

    mockMvc.post("/assessments/$assessmentId/archive") {
      asProfile("profile-a")
    }.andExpect { status { isOk() } }
  }
}