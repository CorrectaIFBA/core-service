-- Final evaluation of a submission: compilation outcome and the result of every test case.
-- No grade is computed here; the score columns were never written (FINAL was not implemented), so they go.

ALTER TABLE evaluations
    DROP COLUMN automated_score,
    ADD COLUMN workspace_id          VARCHAR(255) NOT NULL,
    ADD COLUMN assessment_id         VARCHAR(255) NOT NULL,
    ADD COLUMN question_id           VARCHAR(255) NOT NULL,
    ADD COLUMN student_profile_id    VARCHAR(255) NOT NULL,
    ADD COLUMN revision              BIGINT       NOT NULL,
    ADD COLUMN compilation_succeeded BOOLEAN,
    ADD COLUMN compilation_message   TEXT,
    ADD COLUMN error_message         TEXT,
    ADD COLUMN last_sequence_number  BIGINT;

-- One evaluation per submission, so a redelivered trigger cannot dispatch twice.
DROP INDEX idx_evaluations_submission_id;
CREATE UNIQUE INDEX uk_evaluations_submission_id ON evaluations (submission_id);
CREATE INDEX idx_evaluations_assessment_student ON evaluations (assessment_id, student_profile_id);

ALTER TABLE test_case_results
    DROP COLUMN score,
    DROP COLUMN max_score,
    ADD COLUMN position INTEGER      NOT NULL,
    ADD COLUMN type     VARCHAR(255) NOT NULL;
