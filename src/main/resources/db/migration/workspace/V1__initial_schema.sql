-- Schema of the workspace module (core-service).
-- Flyway runs it with search_path set to the module schema, so names are unqualified.

CREATE TABLE assessment_question_draft_revisions (
    id character varying(255) NOT NULL,
    workspace_id character varying(255) NOT NULL,
    language character varying(255) NOT NULL,
    source_code text NOT NULL,
    revision integer NOT NULL,
    created_at timestamp(6) with time zone NOT NULL
);

CREATE TABLE assessment_question_submissions (
    id character varying(255) NOT NULL,
    workspace_id character varying(255) NOT NULL,
    submission_number integer NOT NULL,
    status character varying(255) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    draft_revision_id character varying(255) NOT NULL,
    CONSTRAINT assessment_question_submissions_status_check CHECK (status IN ('ACTIVE', 'SUPERSEDED'))
);

CREATE TABLE assessment_question_workspaces (
    id character varying(255) NOT NULL,
    assessment_id character varying(255) NOT NULL,
    question_id character varying(255) NOT NULL,
    student_profile_id character varying(255) NOT NULL,
    entity_version bigint,
    current_revision integer NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL
);

ALTER TABLE assessment_question_draft_revisions
    ADD CONSTRAINT assessment_question_draft_revisions_pkey PRIMARY KEY (id);

ALTER TABLE assessment_question_submissions
    ADD CONSTRAINT assessment_question_submissions_pkey PRIMARY KEY (id);

ALTER TABLE assessment_question_workspaces
    ADD CONSTRAINT assessment_question_workspaces_pkey PRIMARY KEY (id);

CREATE INDEX idx_draft_revision_workspace_created_at ON assessment_question_draft_revisions USING btree (workspace_id, created_at);

CREATE UNIQUE INDEX idx_draft_revision_workspace_revision ON assessment_question_draft_revisions USING btree (workspace_id, revision);

CREATE INDEX idx_submission_workspace_created_at ON assessment_question_submissions USING btree (workspace_id, created_at);

CREATE UNIQUE INDEX idx_submission_workspace_submission_number ON assessment_question_submissions USING btree (workspace_id, submission_number);

CREATE INDEX idx_workspace_assessment_question ON assessment_question_workspaces USING btree (assessment_id, question_id);

CREATE UNIQUE INDEX idx_workspace_student_assessment_question ON assessment_question_workspaces USING btree (student_profile_id, assessment_id, question_id);

CREATE INDEX idx_workspace_student_profile ON assessment_question_workspaces USING btree (student_profile_id);

CREATE UNIQUE INDEX uk_submission_active_workspace ON assessment_question_submissions USING btree (workspace_id) WHERE ((status)::text = 'ACTIVE'::text);

CREATE UNIQUE INDEX uk_submission_draft_revision ON assessment_question_submissions USING btree (draft_revision_id);

ALTER TABLE assessment_question_draft_revisions
    ADD CONSTRAINT fk_draft_revision_workspace FOREIGN KEY (workspace_id) REFERENCES assessment_question_workspaces(id);

ALTER TABLE assessment_question_submissions
    ADD CONSTRAINT fk_submission_draft_revision FOREIGN KEY (draft_revision_id) REFERENCES assessment_question_draft_revisions(id);

ALTER TABLE assessment_question_submissions
    ADD CONSTRAINT fk_submission_workspace FOREIGN KEY (workspace_id) REFERENCES assessment_question_workspaces(id);
