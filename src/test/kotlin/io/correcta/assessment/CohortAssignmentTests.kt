package io.correcta.assessment

import io.correcta.cohort.api.CohortMembershipApi
import io.correcta.cohort.api.CohortMembershipView
import io.correcta.core.security.IdentityHeaders
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.post

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class CohortAssignmentTests(
  @Autowired val mockMvc: MockMvc,
) {

  @MockitoBean
  lateinit var cohortMembershipApi: CohortMembershipApi

  @Test
  fun `assigns the assessment to a cohort where the caller is active faculty`() {
    `when`(cohortMembershipApi.findCurrentMembership("cohort-1", "faculty-a"))
      .thenReturn(CohortMembershipView("cohort-1", "ACTIVE", "faculty-a", "FACULTY"))

    createAssessment("faculty-a", "cohort-1").andExpect {
      status { isCreated() }
      jsonPath("$.cohortId") { value("cohort-1") }
    }
  }

  @Test
  fun `rejects students, non-members and inactive cohorts`() {
    `when`(cohortMembershipApi.findCurrentMembership("cohort-1", "student-a"))
      .thenReturn(CohortMembershipView("cohort-1", "ACTIVE", "student-a", "STUDENT"))
    `when`(cohortMembershipApi.findCurrentMembership("cohort-1", "outsider"))
      .thenReturn(null)
    `when`(cohortMembershipApi.findCurrentMembership("cohort-2", "faculty-a"))
      .thenReturn(CohortMembershipView("cohort-2", "ARCHIVED", "faculty-a", "FACULTY"))

    createAssessment("student-a", "cohort-1").andExpect { status { isForbidden() } }
    createAssessment("outsider", "cohort-1").andExpect { status { isForbidden() } }
    createAssessment("faculty-a", "cohort-2").andExpect { status { isConflict() } }
  }

  private fun createAssessment(profileId: String, cohortId: String): ResultActionsDsl = mockMvc.post("/api/v1/assessments") {
    header(IdentityHeaders.PROFILE_ID, profileId)
    contentType = MediaType.APPLICATION_JSON
    content = """{"title": "Lista 1", "cohortId": "$cohortId"}"""
  }
}