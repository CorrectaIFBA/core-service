package io.correcta.assessment.repositories

import io.correcta.assessment.entities.AssessmentQuestionCriterion
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/** Persistence of [AssessmentQuestionCriterion]. */
@Repository
interface AssessmentQuestionCriterionRepository : JpaRepository<AssessmentQuestionCriterion, String> {
  fun findByQuestionIdAndIdInOrderByCreatedAtAsc(
    questionId: String,
    ids: Collection<String>,
  ): List<AssessmentQuestionCriterion>

  fun findByQuestionIdOrderByCreatedAtAsc(questionId: String): List<AssessmentQuestionCriterion>

  fun findByIdAndQuestionId(id: String, questionId: String): AssessmentQuestionCriterion?
}