package io.correcta.evaluation.repositories

import io.correcta.evaluation.entities.Evaluation
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.stereotype.Repository

@Repository
interface EvaluationRepository :
  JpaRepository<Evaluation, String>,
  JpaSpecificationExecutor<Evaluation> {

  fun existsBySubmissionId(submissionId: String): Boolean

  fun findBySubmissionId(submissionId: String): Evaluation?

  fun findByTestCaseDispatchId(testCaseDispatchId: String): Evaluation?

  fun findByCriteriaDispatchId(criteriaDispatchId: String): Evaluation?

  @EntityGraph(attributePaths = ["testCaseResults"])
  fun findByAssessmentIdAndStudentProfileId(assessmentId: String, studentProfileId: String): List<Evaluation>

  @EntityGraph(attributePaths = ["testCaseResults"])
  fun findByAssessmentId(assessmentId: String): List<Evaluation>
}