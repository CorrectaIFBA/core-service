-- Schema of the assessment module (core-service).
-- Flyway runs it with search_path set to the module schema, so names are unqualified.

CREATE TABLE assessment_parameters (
    id character varying(255) NOT NULL,
    assessment_id character varying(255) NOT NULL,
    can_be_submitted_after_due_date boolean NOT NULL,
    maximum_time_allowed integer,
    can_view_definitive_testcase_scoring_after_submission boolean NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    show_compilation_errors boolean DEFAULT true NOT NULL,
    show_testcase_scoring_only_after_grading boolean DEFAULT false NOT NULL,
    show_assigned_grades boolean DEFAULT true NOT NULL
);

CREATE TABLE assessment_parameters_change_log (
    id character varying(255) NOT NULL,
    assessment_id character varying(255) NOT NULL,
    changer_profile_id character varying(255),
    parameter_name character varying(255) NOT NULL,
    old_value character varying(255) NOT NULL,
    new_value character varying(255) NOT NULL,
    changed_at timestamp(6) with time zone NOT NULL
);

CREATE TABLE assessment_question_code_drafts (
    question_id character varying(255) NOT NULL,
    language character varying(255) NOT NULL,
    code text NOT NULL,
    harness text DEFAULT ''::text,
    CONSTRAINT assessment_question_code_drafts_language_check CHECK (((language)::text = 'C'::text))
);

CREATE TABLE assessment_question_criteria (
    id character varying(255) NOT NULL,
    assessment_question_id character varying(255) NOT NULL,
    description text NOT NULL,
    weight double precision NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    title text NOT NULL,
    CONSTRAINT assessment_question_criteria_weight_check CHECK ((weight > (0)::double precision))
);

CREATE TABLE assessment_question_result_logs (
    id character varying(255) NOT NULL,
    result_id character varying(255) NOT NULL,
    score numeric(5,2),
    comment text,
    updated_by_profile_id character varying(255),
    created_at timestamp(6) with time zone NOT NULL
);

CREATE TABLE assessment_question_results (
    id character varying(255) NOT NULL,
    question_id character varying(255) NOT NULL,
    student_profile_id character varying(255) NOT NULL,
    score numeric(5,2),
    comment text,
    graded_by_profile_id character varying(255),
    graded_at timestamp(6) with time zone,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL
);

CREATE TABLE assessment_question_testcases (
    id character varying(255) NOT NULL,
    assessment_question_id character varying(255) NOT NULL,
    "position" integer NOT NULL,
    input text NOT NULL,
    expected_output text NOT NULL,
    time_limit_seconds integer NOT NULL,
    memory_limit_mb integer NOT NULL,
    type character varying(255) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT assessment_question_testcases_type_check CHECK (type IN ('PUBLIC', 'PRIVATE', 'EVALUATION'))
);

CREATE TABLE assessment_questions (
    id character varying(255) NOT NULL,
    assessment_id character varying(255) NOT NULL,
    "position" integer NOT NULL,
    statement text NOT NULL,
    maximum_grade numeric(38,2) NOT NULL,
    allow_copy_pasting boolean NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    title character varying(255) NOT NULL,
    slug character varying(160) NOT NULL
);

CREATE TABLE assessment_results (
    id character varying(255) NOT NULL,
    assessment_id character varying(255) NOT NULL,
    student_profile_id character varying(255) NOT NULL,
    final_score numeric(5,2),
    general_comment text,
    graded_by_profile_id character varying(255),
    graded_at timestamp(6) with time zone,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL
);

CREATE TABLE assessment_session_events (
    id character varying(255) NOT NULL,
    session_id character varying(255) NOT NULL,
    type character varying(64) NOT NULL,
    occurred_at timestamp(6) with time zone NOT NULL,
    received_at timestamp(6) with time zone NOT NULL,
    actor_profile_id character varying(255),
    detail text
);

CREATE TABLE assessment_sessions (
    id character varying(255) NOT NULL,
    assessment_id character varying(255) NOT NULL,
    student_profile_id character varying(255) NOT NULL,
    state character varying(255) NOT NULL,
    last_heartbeat_at timestamp(6) with time zone,
    finished_at timestamp(6) with time zone,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    started_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone,
    open_seconds integer DEFAULT 0 NOT NULL,
    CONSTRAINT assessment_sessions_state_check CHECK (state IN ('IN_PROGRESS', 'SUBMITTED', 'EXPIRED', 'ABANDONED'))
);

CREATE TABLE assessments (
    id character varying(255) NOT NULL,
    owner_profile_id character varying(255) NOT NULL,
    cohort_id character varying(255),
    title character varying(255) NOT NULL,
    description character varying(1024),
    state character varying(255) NOT NULL,
    due_date timestamp(6) with time zone,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    slug character varying(160) NOT NULL,
    CONSTRAINT assessments_state_check CHECK (state IN ('DRAFT', 'PUBLISHED', 'ARCHIVED'))
);

ALTER TABLE assessment_parameters
    ADD CONSTRAINT assessment_parameters_assessment_id_key UNIQUE (assessment_id);

ALTER TABLE assessment_parameters_change_log
    ADD CONSTRAINT assessment_parameters_change_log_pkey PRIMARY KEY (id);

ALTER TABLE assessment_parameters
    ADD CONSTRAINT assessment_parameters_pkey PRIMARY KEY (id);

ALTER TABLE assessment_question_criteria
    ADD CONSTRAINT assessment_question_criteria_pkey PRIMARY KEY (id);

ALTER TABLE assessment_question_result_logs
    ADD CONSTRAINT assessment_question_result_logs_pkey PRIMARY KEY (id);

ALTER TABLE assessment_question_results
    ADD CONSTRAINT assessment_question_results_pkey PRIMARY KEY (id);

ALTER TABLE assessment_question_testcases
    ADD CONSTRAINT assessment_question_testcases_pkey PRIMARY KEY (id);

ALTER TABLE assessment_questions
    ADD CONSTRAINT assessment_questions_pkey PRIMARY KEY (id);

ALTER TABLE assessment_results
    ADD CONSTRAINT assessment_results_pkey PRIMARY KEY (id);

ALTER TABLE assessment_session_events
    ADD CONSTRAINT assessment_session_events_pkey PRIMARY KEY (id);

ALTER TABLE assessment_sessions
    ADD CONSTRAINT assessment_sessions_pkey PRIMARY KEY (id);

ALTER TABLE assessments
    ADD CONSTRAINT assessments_pkey PRIMARY KEY (id);

ALTER TABLE assessments
    ADD CONSTRAINT uk_assessment_cohort_slug UNIQUE (cohort_id, slug);

ALTER TABLE assessment_questions
    ADD CONSTRAINT uk_assessment_question_assessment_position UNIQUE (assessment_id, "position");

ALTER TABLE assessment_questions
    ADD CONSTRAINT uk_assessment_question_assessment_slug UNIQUE (assessment_id, slug);

ALTER TABLE assessment_question_testcases
    ADD CONSTRAINT uk_assessment_question_testcase_question_position UNIQUE (assessment_question_id, "position");

ALTER TABLE assessment_results
    ADD CONSTRAINT uk_assessment_result_assessment_student UNIQUE (assessment_id, student_profile_id);

ALTER TABLE assessment_question_results
    ADD CONSTRAINT uk_assessment_result_question_student UNIQUE (question_id, student_profile_id);

ALTER TABLE assessment_sessions
    ADD CONSTRAINT uk_assessment_session_assessment_student UNIQUE (assessment_id, student_profile_id);

ALTER TABLE assessment_question_code_drafts
    ADD CONSTRAINT uk_question_code_draft_language UNIQUE (question_id, language);

CREATE INDEX idx_assessment_cohort ON assessments USING btree (cohort_id);

CREATE INDEX idx_assessment_owner_profile ON assessments USING btree (owner_profile_id);

CREATE INDEX idx_assessment_parameters_assessment ON assessment_parameters USING btree (assessment_id);

CREATE INDEX idx_assessment_parameters_change_log_assessment ON assessment_parameters_change_log USING btree (assessment_id);

CREATE INDEX idx_assessment_parameters_change_log_changed_at ON assessment_parameters_change_log USING btree (changed_at);

CREATE INDEX idx_assessment_parameters_change_log_changer_profile ON assessment_parameters_change_log USING btree (changer_profile_id);

CREATE INDEX idx_assessment_question_assessment_position ON assessment_questions USING btree (assessment_id, "position");

CREATE INDEX idx_assessment_question_criteria_question_created_at ON assessment_question_criteria USING btree (assessment_question_id, created_at);

CREATE INDEX idx_assessment_question_result_log_result ON assessment_question_result_logs USING btree (result_id);

CREATE INDEX idx_assessment_question_result_student_profile ON assessment_question_results USING btree (student_profile_id);

CREATE INDEX idx_assessment_question_testcase_question_position ON assessment_question_testcases USING btree (assessment_question_id, "position");

CREATE INDEX idx_assessment_result_student_profile ON assessment_results USING btree (student_profile_id);

CREATE INDEX idx_assessment_session_events_session ON assessment_session_events USING btree (session_id, occurred_at);

CREATE INDEX idx_assessment_session_student_profile ON assessment_sessions USING btree (student_profile_id);

ALTER TABLE assessment_parameters
    ADD CONSTRAINT fk_assessment_parameters_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id);

ALTER TABLE assessment_parameters_change_log
    ADD CONSTRAINT fk_assessment_parameters_change_log_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id);

ALTER TABLE assessment_question_code_drafts
    ADD CONSTRAINT fk_assessment_question_code_drafts_question FOREIGN KEY (question_id) REFERENCES assessment_questions(id);

ALTER TABLE assessment_question_criteria
    ADD CONSTRAINT fk_assessment_question_criteria_question FOREIGN KEY (assessment_question_id) REFERENCES assessment_questions(id) ON DELETE CASCADE;

ALTER TABLE assessment_question_result_logs
    ADD CONSTRAINT fk_assessment_question_result_logs_result FOREIGN KEY (result_id) REFERENCES assessment_question_results(id);

ALTER TABLE assessment_question_results
    ADD CONSTRAINT fk_assessment_question_results_question FOREIGN KEY (question_id) REFERENCES assessment_questions(id);

ALTER TABLE assessment_question_testcases
    ADD CONSTRAINT fk_assessment_question_testcases_question FOREIGN KEY (assessment_question_id) REFERENCES assessment_questions(id) ON DELETE CASCADE;

ALTER TABLE assessment_questions
    ADD CONSTRAINT fk_assessment_questions_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id);

ALTER TABLE assessment_results
    ADD CONSTRAINT fk_assessment_results_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id);

ALTER TABLE assessment_session_events
    ADD CONSTRAINT fk_assessment_session_events_session FOREIGN KEY (session_id) REFERENCES assessment_sessions(id) ON DELETE CASCADE;

ALTER TABLE assessment_sessions
    ADD CONSTRAINT fk_assessment_sessions_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id);
