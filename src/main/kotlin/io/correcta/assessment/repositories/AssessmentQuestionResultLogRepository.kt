package io.correcta.assessment.repositories

import io.correcta.assessment.entities.AssessmentQuestionResultLog
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

/** Persistence of [AssessmentQuestionResultLog]. */
@Repository
interface AssessmentQuestionResultLogRepository : JpaRepository<AssessmentQuestionResultLog, String> {
  @Query(
    """
    SELECT log
    FROM AssessmentQuestionResultLog log
    WHERE log.result.question.assessment.id = :assessmentId
      AND log.result.question.id = :questionId
      AND log.result.studentProfileId = :studentProfileId
    ORDER BY log.createdAt DESC
    """,
  )
  fun findAllByAssessmentIdAndQuestionIdAndStudentProfileId(
    assessmentId: String,
    questionId: String,
    studentProfileId: String,
  ): List<AssessmentQuestionResultLog>

  @Query(
    """
    SELECT log
    FROM AssessmentQuestionResultLog log
    JOIN FETCH log.result result
    JOIN FETCH result.question question
    WHERE question.assessment.id = :assessmentId
      AND result.studentProfileId = :studentProfileId
    ORDER BY log.createdAt DESC
    """,
  )
  fun findAllByAssessmentIdAndStudentProfileId(assessmentId: String, studentProfileId: String): List<AssessmentQuestionResultLog>
}