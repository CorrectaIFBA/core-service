package io.correcta.evaluation.entities

import java.time.Instant

data class PreviewExecution(
  val id: String,
  val workspaceId: String,
  val assessmentId: String,
  val questionId: String,
  val studentProfileId: String,
  val revision: Long,
  val compilationMessage: String? = null,
  val compilationSucceeded: Boolean? = null,
  val errorMessage: String? = null,
  val testCases: List<PreviewExecutionTestCase> = emptyList(),
  val testCaseResults: MutableList<PreviewExecutionTestCaseResult> = mutableListOf(),
  val status: PreviewExecutionStatus,
  val lastSequenceNumber: Long? = null,
  val createdAt: Instant,
  val updatedAt: Instant,
)