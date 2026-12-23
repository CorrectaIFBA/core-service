package io.correcta.evaluation.repositories

import io.correcta.evaluation.entities.Evaluation
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Lock
import org.springframework.stereotype.Repository

@Repository
interface EvaluationRepository :
  JpaRepository<Evaluation, String>,
  JpaSpecificationExecutor<Evaluation> {

  fun existsBySubmissionId(submissionId: String): Boolean

  // The finders below lock the evaluation: a re-evaluation, the events of a run and a deletion change it concurrently, and
  // an event applied over a newer run would bring the old dispatcher id back.

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  fun findBySubmissionId(submissionId: String): Evaluation?

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  fun findByTestCaseDispatchId(testCaseDispatchId: String): Evaluation?

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  fun findByCriteriaDispatchId(criteriaDispatchId: String): Evaluation?

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  fun findByAssessmentIdAndQuestionId(assessmentId: String, questionId: String): List<Evaluation>

  @EntityGraph(attributePaths = ["testCaseResults"])
  fun findByAssessmentIdAndStudentProfileId(assessmentId: String, studentProfileId: String): List<Evaluation>

  @EntityGraph(attributePaths = ["testCaseResults"])
  fun findByAssessmentId(assessmentId: String): List<Evaluation>
}