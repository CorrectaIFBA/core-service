package io.correcta.evaluation.entities

import io.correcta.evaluation.models.enums.TestcaseType
import jakarta.persistence.*
import org.hibernate.annotations.UuidGenerator
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.Instant

@Entity
@Table(
  schema = "evaluation",
  name = "test_case_results",
  indexes = [
    Index(
      name = "idx_test_case_result_evaluation",
      columnList = "evaluation_id",
    ),
    Index(
      name = "uk_test_case_result_evaluation_testcase",
      columnList = "evaluation_id, test_case_id",
      unique = true,
    ),
  ],
)
class TestCaseResult(
  @Id
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  var id: String? = null,

  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(
    name = "evaluation_id",
    nullable = false,
    updatable = false,
  )
  var evaluation: Evaluation,

  @Column(name = "test_case_id", nullable = false, updatable = false)
  var testCaseId: String,

  @Column(nullable = false, updatable = false)
  var position: Int,

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  var type: TestcaseType,

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  var status: TestCaseResultStatus = TestCaseResultStatus.PENDING,

  @Column(name = "execution_time_ms")
  var executionTimeMs: Long? = null,

  @Column(name = "memory_usage_bytes")
  var memoryUsageBytes: Long? = null,

  @Column(name = "actual_output", columnDefinition = "TEXT")
  var actualOutput: String? = null,

  @Column(name = "error_message", columnDefinition = "TEXT")
  var errorMessage: String? = null,

  var startedAt: Instant? = null,

  var completedAt: Instant? = null,
)