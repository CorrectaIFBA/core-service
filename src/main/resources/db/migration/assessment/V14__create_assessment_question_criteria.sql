-- Criteria the LLM evaluation checks a question's answers against.
--
-- A criterion's weight is relative: its share of the question's grade is its
-- weight over the sum of the weights of the question's criteria.
--
-- Deleting a question removes its criteria with it, so the question service
-- does not have to delete them one by one first.

CREATE TABLE IF NOT EXISTS assessment_question_criteria (
    id                     VARCHAR(255)                NOT NULL,
    assessment_question_id VARCHAR(255)                NOT NULL,
    description            TEXT                        NOT NULL,
    weight                 DOUBLE PRECISION            NOT NULL,
    created_at             TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at             TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT assessment_question_criteria_pkey PRIMARY KEY (id),
    CONSTRAINT assessment_question_criteria_weight_check CHECK (weight > 0),
    CONSTRAINT fk_assessment_question_criteria_question FOREIGN KEY (assessment_question_id)
        REFERENCES assessment_questions (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_assessment_question_criteria_question_created_at
    ON assessment_question_criteria (assessment_question_id, created_at);
