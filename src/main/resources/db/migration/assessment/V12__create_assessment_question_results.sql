-- Scores and faculty comments move from one row per assessment (assessment_results) to one row per question.
-- assessment_results is kept; no entity maps it anymore.

CREATE TABLE IF NOT EXISTS assessment_question_results (
    id                   VARCHAR(255)                NOT NULL,
    question_id          VARCHAR(255)                NOT NULL,
    student_profile_id   VARCHAR(255)                NOT NULL,
    score                NUMERIC(5, 2),
    comment              TEXT,
    graded_by_profile_id VARCHAR(255),
    graded_at            TIMESTAMP(6) WITH TIME ZONE,
    created_at           TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT assessment_question_results_pkey PRIMARY KEY (id),
    CONSTRAINT uk_assessment_result_question_student UNIQUE (question_id, student_profile_id),
    CONSTRAINT fk_assessment_question_results_question FOREIGN KEY (question_id) REFERENCES assessment_questions (id)
);

CREATE INDEX IF NOT EXISTS idx_assessment_question_result_student_profile
    ON assessment_question_results (student_profile_id);

CREATE TABLE IF NOT EXISTS assessment_question_result_logs (
    id                    VARCHAR(255)                NOT NULL,
    result_id             VARCHAR(255)                NOT NULL,
    score                 NUMERIC(5, 2),
    comment               TEXT,
    updated_by_profile_id VARCHAR(255),
    created_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT assessment_question_result_logs_pkey PRIMARY KEY (id),
    CONSTRAINT fk_assessment_question_result_logs_result FOREIGN KEY (result_id) REFERENCES assessment_question_results (id)
);

CREATE INDEX IF NOT EXISTS idx_assessment_question_result_log_result
    ON assessment_question_result_logs (result_id);
