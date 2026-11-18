package io.correcta.assessment.repositories

import io.correcta.assessment.entities.AssessmentQuestionResult
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.Optional

/** Persistence of [AssessmentQuestionResult]. */
@Repository
interface AssessmentQuestionResultRepository : JpaRepository<AssessmentQuestionResult, String> {
  fun findAllByQuestionId(questionId: String): List<AssessmentQuestionResult>
  fun findAllByQuestion_Assessment_IdInAndStudentProfileId(assessmentIds: List<String>, studentProfileId: String): List<AssessmentQuestionResult>
  fun findByQuestionIdAndStudentProfileId(questionId: String, studentProfileId: String): Optional<AssessmentQuestionResult>
  fun findAllByQuestion_Assessment_Id(assessmentId: String): List<AssessmentQuestionResult>
  fun findAllByQuestion_Assessment_IdAndStudentProfileId(assessmentId: String, studentProfileId: String): List<AssessmentQuestionResult>
  fun countByQuestion_Assessment_IdAndStudentProfileIdAndScoreIsNotNull(assessmentId: String, studentProfileId: String): Long

  /** How many questions of the assessment each student has a score in. Students without any are absent. */
  @Query(
    """
    select r.studentProfileId as studentProfileId, count(r) as gradedCount
    from AssessmentQuestionResult r
    where r.question.assessment.id = :assessmentId and r.score is not null
    group by r.studentProfileId
    """,
  )
  fun countGradedQuestionsPerStudent(assessmentId: String): List<GradedQuestionCount>

  /** Projection of [countGradedQuestionsPerStudent]. */
  interface GradedQuestionCount {
    val studentProfileId: String
    val gradedCount: Long
  }
}