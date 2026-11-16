ALTER TABLE evaluations
    ADD COLUMN submission_id    VARCHAR(255)     NOT NULL,
    ADD COLUMN status           VARCHAR(255)     NOT NULL,
    ADD COLUMN automated_score  DOUBLE PRECISION NOT NULL;

CREATE INDEX idx_evaluations_submission_id ON evaluations (submission_id);

CREATE TABLE test_case_results (
    id                 VARCHAR(255)   NOT NULL,
    evaluation_id      VARCHAR(255)   NOT NULL,
    test_case_id       VARCHAR(255)   NOT NULL,
    status             VARCHAR(255)   NOT NULL,
    execution_time_ms  BIGINT,
    memory_usage_bytes BIGINT,
    actual_output      TEXT,
    error_message      TEXT,
    score              NUMERIC(10, 2),
    max_score          NUMERIC(10, 2) NOT NULL,
    started_at         TIMESTAMP(6) WITH TIME ZONE,
    completed_at       TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT test_case_results_pkey PRIMARY KEY (id),
    CONSTRAINT fk_test_case_results_evaluation FOREIGN KEY (evaluation_id) REFERENCES evaluations (id)
);

CREATE INDEX idx_test_case_result_evaluation ON test_case_results (evaluation_id);
CREATE UNIQUE INDEX uk_test_case_result_evaluation_testcase ON test_case_results (evaluation_id, test_case_id);
