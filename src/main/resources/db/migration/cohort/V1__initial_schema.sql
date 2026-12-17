-- Schema of the cohort module (core-service).
-- Flyway runs it with search_path set to the module schema, so names are unqualified.

CREATE TABLE cohort_invitation_codes (
    id character varying(255) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    created_by_profile_id character varying(255) NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    revoked_at timestamp(6) with time zone,
    state character varying(20) NOT NULL,
    cohort_id character varying(255) NOT NULL,
    code character varying(16) NOT NULL,
    CONSTRAINT cohort_invitation_codes_state_check CHECK (state IN ('ACTIVE', 'EXPIRED', 'REVOKED'))
);

CREATE TABLE cohort_membership_invitations (
    id character varying(255) NOT NULL,
    accepted_at timestamp(6) with time zone,
    expires_at timestamp(6) with time zone,
    invited_at timestamp(6) with time zone NOT NULL,
    invited_by_profile_id character varying(255) NOT NULL,
    profile_id character varying(255) NOT NULL,
    rejected_at timestamp(6) with time zone,
    revoked_at timestamp(6) with time zone,
    role character varying(20) NOT NULL,
    state character varying(20) NOT NULL,
    cohort_id character varying(255) NOT NULL,
    CONSTRAINT cohort_membership_invitations_role_check CHECK (role IN ('STUDENT', 'FACULTY')),
    CONSTRAINT cohort_membership_invitations_state_check CHECK (state IN ('PENDING', 'ACCEPTED', 'REJECTED', 'REVOKED', 'EXPIRED'))
);

CREATE TABLE cohort_memberships (
    id character varying(255) NOT NULL,
    joined_at timestamp(6) with time zone NOT NULL,
    left_at timestamp(6) with time zone,
    profile_id character varying(255) NOT NULL,
    role character varying(20) NOT NULL,
    cohort_id character varying(255) NOT NULL,
    CONSTRAINT cohort_memberships_role_check CHECK (role IN ('STUDENT', 'FACULTY'))
);

CREATE TABLE cohorts (
    id character varying(255) NOT NULL,
    archived_at timestamp(6) with time zone,
    created_at timestamp(6) with time zone NOT NULL,
    description character varying(1024),
    owner_profile_id character varying(255) NOT NULL,
    slug character varying(160) NOT NULL,
    state character varying(20) NOT NULL,
    title character varying(255) NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    public_code character varying(6) NOT NULL,
    CONSTRAINT cohorts_state_check CHECK (state IN ('DRAFT', 'ACTIVE', 'ARCHIVED'))
);

ALTER TABLE cohort_invitation_codes
    ADD CONSTRAINT cohort_invitation_codes_pkey PRIMARY KEY (id);

ALTER TABLE cohort_membership_invitations
    ADD CONSTRAINT cohort_membership_invitations_pkey PRIMARY KEY (id);

ALTER TABLE cohort_memberships
    ADD CONSTRAINT cohort_memberships_pkey PRIMARY KEY (id);

ALTER TABLE cohorts
    ADD CONSTRAINT cohorts_pkey PRIMARY KEY (id);

ALTER TABLE cohort_invitation_codes
    ADD CONSTRAINT uk_cohort_invitation_code UNIQUE (code);

ALTER TABLE cohort_memberships
    ADD CONSTRAINT uk_cohort_membership_cohort_profile UNIQUE (cohort_id, profile_id);

ALTER TABLE cohorts
    ADD CONSTRAINT uk_cohort_public_code UNIQUE (public_code);

CREATE INDEX idx_cohort_invitation_cohort ON cohort_invitation_codes USING btree (cohort_id);

CREATE INDEX idx_cohort_invitation_state_expires ON cohort_invitation_codes USING btree (state, expires_at);

CREATE INDEX idx_cohort_membership_cohort_role ON cohort_memberships USING btree (cohort_id, role);

CREATE INDEX idx_cohort_membership_invitation_cohort ON cohort_membership_invitations USING btree (cohort_id);

CREATE INDEX idx_cohort_membership_invitation_cohort_profile ON cohort_membership_invitations USING btree (cohort_id, profile_id);

CREATE INDEX idx_cohort_membership_invitation_profile ON cohort_membership_invitations USING btree (profile_id);

CREATE INDEX idx_cohort_membership_profile ON cohort_memberships USING btree (profile_id);

CREATE INDEX idx_cohort_owner_profile ON cohorts USING btree (owner_profile_id);

CREATE INDEX idx_cohort_slug ON cohorts USING btree (slug);

ALTER TABLE cohort_invitation_codes
    ADD CONSTRAINT fk_cohort_invitation_codes_cohort FOREIGN KEY (cohort_id) REFERENCES cohorts(id);

ALTER TABLE cohort_membership_invitations
    ADD CONSTRAINT fk_cohort_membership_invitations_cohort FOREIGN KEY (cohort_id) REFERENCES cohorts(id);

ALTER TABLE cohort_memberships
    ADD CONSTRAINT fk_cohort_memberships_cohort FOREIGN KEY (cohort_id) REFERENCES cohorts(id);
