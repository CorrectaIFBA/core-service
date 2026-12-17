-- Schema of the evaluation module (core-service).
-- Flyway runs it with search_path set to the module schema, so names are unqualified.

CREATE TABLE criterion_evidence_positions (
    criterion_evidence_id character varying(255) NOT NULL,
    ordinal integer NOT NULL,
    start_line integer NOT NULL,
    start_column integer,
    end_line integer NOT NULL,
    end_column integer,
    CONSTRAINT ck_criterion_evidence_positions_columns CHECK ((((start_column IS NULL) AND (end_column IS NULL)) OR ((start_column >= 1) AND (end_column >= 1) AND ((end_line > start_line) OR (end_column >= start_column))))),
    CONSTRAINT ck_criterion_evidence_positions_lines CHECK (((start_line >= 1) AND (end_line >= start_line)))
);

CREATE TABLE criterion_evidences (
    id character varying(255) NOT NULL,
    criterion_result_id character varying(255) NOT NULL,
    ordinal integer NOT NULL,
    type character varying(255) NOT NULL,
    impact numeric(3,2) NOT NULL,
    comment text NOT NULL,
    CONSTRAINT ck_criterion_evidences_impact CHECK (((impact >= ('-1'::integer)::numeric) AND (impact <= (1)::numeric))),
    CONSTRAINT ck_criterion_evidences_type CHECK (type IN ('POSITIVE', 'NEGATIVE', 'WARNING', 'INFO'))
);

CREATE TABLE criterion_results (
    id character varying(255) NOT NULL,
    evaluation_id character varying(255) NOT NULL,
    criterion_id character varying(255) NOT NULL,
    description text NOT NULL,
    weight double precision NOT NULL,
    rating numeric(3,2),
    comment text,
    completed_at timestamp(6) with time zone,
    title text NOT NULL,
    CONSTRAINT ck_criterion_results_rating CHECK (((rating >= (0)::numeric) AND (rating <= (1)::numeric)))
);

CREATE TABLE evaluations (
    id character varying(255) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    submission_id character varying(255) NOT NULL,
    status character varying(255) NOT NULL,
    workspace_id character varying(255) NOT NULL,
    assessment_id character varying(255) NOT NULL,
    question_id character varying(255) NOT NULL,
    student_profile_id character varying(255) NOT NULL,
    revision bigint NOT NULL,
    compilation_succeeded boolean,
    compilation_message text,
    error_message text,
    last_sequence_number bigint,
    test_case_evaluation_status character varying(255) NOT NULL,
    criteria_evaluation_status character varying(255) NOT NULL,
    criteria_last_sequence_number bigint,
    criteria_error_message text,
    test_case_dispatch_id character varying(255) NOT NULL,
    criteria_dispatch_id character varying(255) NOT NULL
);

CREATE TABLE test_case_results (
    id character varying(255) NOT NULL,
    evaluation_id character varying(255) NOT NULL,
    test_case_id character varying(255) NOT NULL,
    status character varying(255) NOT NULL,
    execution_time_ms bigint,
    memory_usage_bytes bigint,
    actual_output text,
    error_message text,
    started_at timestamp(6) with time zone,
    completed_at timestamp(6) with time zone,
    "position" integer NOT NULL,
    type character varying(255) NOT NULL
);

ALTER TABLE criterion_evidence_positions
    ADD CONSTRAINT criterion_evidence_positions_pkey PRIMARY KEY (criterion_evidence_id, ordinal);

ALTER TABLE criterion_evidences
    ADD CONSTRAINT criterion_evidences_pkey PRIMARY KEY (id);

ALTER TABLE criterion_results
    ADD CONSTRAINT criterion_results_pkey PRIMARY KEY (id);

ALTER TABLE evaluations
    ADD CONSTRAINT evaluations_pkey PRIMARY KEY (id);

ALTER TABLE test_case_results
    ADD CONSTRAINT test_case_results_pkey PRIMARY KEY (id);

CREATE INDEX idx_criterion_result_evaluation ON criterion_results USING btree (evaluation_id);

CREATE INDEX idx_evaluations_assessment_student ON evaluations USING btree (assessment_id, student_profile_id);

CREATE INDEX idx_test_case_result_evaluation ON test_case_results USING btree (evaluation_id);

CREATE UNIQUE INDEX uk_criterion_evidence_result_ordinal ON criterion_evidences USING btree (criterion_result_id, ordinal);

CREATE UNIQUE INDEX uk_criterion_result_evaluation_criterion ON criterion_results USING btree (evaluation_id, criterion_id);

CREATE UNIQUE INDEX uk_evaluations_criteria_dispatch_id ON evaluations USING btree (criteria_dispatch_id);

CREATE UNIQUE INDEX uk_evaluations_submission_id ON evaluations USING btree (submission_id);

CREATE UNIQUE INDEX uk_evaluations_test_case_dispatch_id ON evaluations USING btree (test_case_dispatch_id);

CREATE UNIQUE INDEX uk_test_case_result_evaluation_testcase ON test_case_results USING btree (evaluation_id, test_case_id);

ALTER TABLE criterion_evidence_positions
    ADD CONSTRAINT fk_criterion_evidence_positions_evidence FOREIGN KEY (criterion_evidence_id) REFERENCES criterion_evidences(id);

ALTER TABLE criterion_evidences
    ADD CONSTRAINT fk_criterion_evidences_criterion_result FOREIGN KEY (criterion_result_id) REFERENCES criterion_results(id);

ALTER TABLE criterion_results
    ADD CONSTRAINT fk_criterion_results_evaluation FOREIGN KEY (evaluation_id) REFERENCES evaluations(id);

ALTER TABLE test_case_results
    ADD CONSTRAINT fk_test_case_results_evaluation FOREIGN KEY (evaluation_id) REFERENCES evaluations(id);
