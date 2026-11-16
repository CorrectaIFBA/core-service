package io.correcta.assessment.repositories

import io.correcta.assessment.entities.AssessmentSessionEvent
import io.correcta.assessment.entities.AssessmentSessionEventType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

/** Persistence of [AssessmentSessionEvent]. */
@Repository
interface AssessmentSessionEventRepository : JpaRepository<AssessmentSessionEvent, String> {
  fun findBySessionIdOrderByOccurredAtAsc(sessionId: String): List<AssessmentSessionEvent>

  @Query(
    "select e.session.id as sessionId, count(e) as total from AssessmentSessionEvent e " +
      "where e.session.assessment.id = :assessmentId and e.type = :type group by e.session.id",
  )
  fun countByTypePerSessionOfAssessment(assessmentId: String, type: AssessmentSessionEventType): List<SessionCount>

  /** Projection of [countByTypePerSessionOfAssessment]. */
  interface SessionCount {
    val sessionId: String
    val total: Long
  }
}