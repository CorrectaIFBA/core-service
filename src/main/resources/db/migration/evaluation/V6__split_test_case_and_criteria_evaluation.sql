-- A FINAL evaluation now has two parts: the test cases (evaluation-worker) and the criteria (LLM gateway).
-- "status" stays as the overall status, so readers of it keep working.
-- Existing rows only ran test cases: their test case status is their overall status, and their criteria part was SKIPPED.

ALTER TABLE evaluations
    ADD COLUMN test_case_evaluation_status VARCHAR(255),
    ADD COLUMN criteria_evaluation_status  VARCHAR(255);

UPDATE evaluations SET test_case_evaluation_status = status, criteria_evaluation_status = 'SKIPPED';

ALTER TABLE evaluations
    ALTER COLUMN test_case_evaluation_status SET NOT NULL,
    ALTER COLUMN criteria_evaluation_status SET NOT NULL;

CREATE TABLE criterion_results (
    id            VARCHAR(255)     NOT NULL,
    evaluation_id VARCHAR(255)     NOT NULL,
    criterion_id  VARCHAR(255)     NOT NULL,
    description   TEXT             NOT NULL,
    weight        DOUBLE PRECISION NOT NULL,
    rating        NUMERIC(3, 2),
    comment       TEXT,
    completed_at  TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT criterion_results_pkey PRIMARY KEY (id),
    CONSTRAINT fk_criterion_results_evaluation FOREIGN KEY (evaluation_id) REFERENCES evaluations (id),
    CONSTRAINT ck_criterion_results_rating CHECK (rating BETWEEN 0 AND 1)
);

CREATE INDEX idx_criterion_result_evaluation ON criterion_results (evaluation_id);
CREATE UNIQUE INDEX uk_criterion_result_evaluation_criterion ON criterion_results (evaluation_id, criterion_id);

-- Evidences the LLM gateway gave for one criterion rating, in the order it sent them.
CREATE TABLE criterion_evidences (
    id                  VARCHAR(255)   NOT NULL,
    criterion_result_id VARCHAR(255)   NOT NULL,
    ordinal             INTEGER        NOT NULL,
    type                VARCHAR(255)   NOT NULL,
    impact              NUMERIC(3, 2)  NOT NULL,
    comment             TEXT           NOT NULL,
    CONSTRAINT criterion_evidences_pkey PRIMARY KEY (id),
    CONSTRAINT fk_criterion_evidences_criterion_result FOREIGN KEY (criterion_result_id) REFERENCES criterion_results (id),
    CONSTRAINT ck_criterion_evidences_type CHECK (type IN ('POSITIVE', 'NEGATIVE', 'WARNING', 'INFO')),
    CONSTRAINT ck_criterion_evidences_impact CHECK (impact BETWEEN -1 AND 1)
);

CREATE UNIQUE INDEX uk_criterion_evidence_result_ordinal ON criterion_evidences (criterion_result_id, ordinal);

-- Source ranges of one evidence. The gateway sends "{line}:{column}-{line}:{column}" or "{line}-{line}";
-- the second form leaves both columns null.
CREATE TABLE criterion_evidence_positions (
    criterion_evidence_id VARCHAR(255) NOT NULL,
    ordinal               INTEGER      NOT NULL,
    start_line            INTEGER      NOT NULL,
    start_column          INTEGER,
    end_line              INTEGER      NOT NULL,
    end_column            INTEGER,
    CONSTRAINT criterion_evidence_positions_pkey PRIMARY KEY (criterion_evidence_id, ordinal),
    CONSTRAINT fk_criterion_evidence_positions_evidence FOREIGN KEY (criterion_evidence_id) REFERENCES criterion_evidences (id),
    CONSTRAINT ck_criterion_evidence_positions_lines CHECK (start_line >= 1 AND end_line >= start_line),
    CONSTRAINT ck_criterion_evidence_positions_columns CHECK (
        (start_column IS NULL AND end_column IS NULL)
        OR (start_column >= 1 AND end_column >= 1 AND (end_line > start_line OR end_column >= start_column))
    )
);
