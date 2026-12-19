package io.correcta.assessment.api

/**
 * Public API of the assessment module for the other modules.
 *
 * Other modules use this package only: never the assessment entities, repositories or services. Enum values travel as
 * their names. Lookups that need a resource throw [io.correcta.core.exceptions.NotFoundException] when it is missing.
 */
interface AssessmentApi {

  /** The assessment, or null when it does not exist. */
  fun findAssessment(assessmentId: String): AssessmentView?

  /** Whether the session of [studentProfileId] still accepts submissions. Throws `NotFoundException` without a session. */
  fun getSessionSubmissionStatus(assessmentId: String, studentProfileId: String): SessionSubmissionStatusView

  /**
   * The question with the code draft of [language] and its test cases of [types] (every type when null or empty),
   * with every field visible. Throws `NotFoundException` when the question does not exist or does not accept [language].
   */
  fun getQuestion(assessmentId: String, questionId: String, language: String, types: Collection<String>? = null): AssessmentQuestionView

  /** Every question of the assessment, ordered by position. Empty when the assessment has none. */
  fun findQuestions(assessmentId: String): List<AssessmentQuestionSummaryView>

  /** Whether every question of the assessment has a grade for [studentProfileId]. True when the assessment has no questions. */
  fun isFullyGraded(assessmentId: String, studentProfileId: String): Boolean

  /**
   * Clears every question grade of [studentProfileId], logged as changed by [actorProfileId]. No access checks: the
   * caller checks that the actor is faculty of the assessment's cohort.
   */
  fun clearStudentGrades(assessmentId: String, studentProfileId: String, actorProfileId: String)

  /**
   * Copies every assessment of [sourceCohortId] into [targetCohortId], with its rules, questions, starting code, test
   * cases and criteria, and gives the copies to [ownerProfileId]. Each copy starts as a draft with no due date. Sessions
   * and grades stay with the original. No access checks: the cohort module decides who may clone.
   */
  fun cloneCohortAssessments(sourceCohortId: String, targetCohortId: String, ownerProfileId: String)
}