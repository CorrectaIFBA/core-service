-- Schema of the identity module (core-service).
-- Flyway runs it with search_path set to the module schema, so names are unqualified.

CREATE TABLE account_activations (
    id character varying(255) NOT NULL,
    consumed_at timestamp(6) with time zone,
    created_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    account_credential_id character varying(255) NOT NULL,
    token_hash character varying(255) NOT NULL
);

CREATE TABLE account_credentials (
    id character varying(255) NOT NULL,
    active boolean NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    institutional_profile_id character varying(255) NOT NULL,
    login character varying(255) NOT NULL,
    password character varying(255)
);

CREATE TABLE account_refresh_tokens (
    id character varying(255) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone,
    revoked_at timestamp(6) with time zone,
    used_at timestamp(6) with time zone,
    account_session_id character varying(255) NOT NULL,
    replaced_by_id character varying(255),
    token_hash character varying(255) NOT NULL
);

CREATE TABLE account_sessions (
    id character varying(255) NOT NULL,
    country_code character varying(2),
    created_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    last_seen_at timestamp(6) with time zone,
    revoked_at timestamp(6) with time zone,
    updated_at timestamp(6) with time zone NOT NULL,
    ip_address character varying(45),
    device_type character varying(50),
    browser character varying(100),
    city character varying(100),
    operating_system character varying(100),
    region character varying(100),
    device_name character varying(150),
    user_agent character varying(1024),
    account_credential_id character varying(255) NOT NULL,
    revocation_reason character varying(255)
);

CREATE TABLE institutional_profiles (
    id character varying(255) NOT NULL,
    active boolean NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    state character varying(20) NOT NULL,
    type character varying(20) NOT NULL,
    email character varying(255) NOT NULL,
    person_id character varying(255) NOT NULL,
    CONSTRAINT institutional_profiles_state_check CHECK (state IN ('PENDING', 'ACTIVE', 'INACTIVE')),
    CONSTRAINT institutional_profiles_type_check CHECK (type IN ('FACULTY', 'STUDENT', 'STAFF'))
);

CREATE TABLE persons (
    id character varying(255) NOT NULL,
    active boolean NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    document_number character varying(255) NOT NULL,
    legal_name character varying(255) NOT NULL,
    social_name character varying(255)
);

ALTER TABLE account_activations
    ADD CONSTRAINT account_activations_pkey PRIMARY KEY (id);

ALTER TABLE account_credentials
    ADD CONSTRAINT account_credentials_institutional_profile_id_key UNIQUE (institutional_profile_id);

ALTER TABLE account_credentials
    ADD CONSTRAINT account_credentials_pkey PRIMARY KEY (id);

ALTER TABLE account_refresh_tokens
    ADD CONSTRAINT account_refresh_tokens_pkey PRIMARY KEY (id);

ALTER TABLE account_refresh_tokens
    ADD CONSTRAINT account_refresh_tokens_replaced_by_id_key UNIQUE (replaced_by_id);

ALTER TABLE account_sessions
    ADD CONSTRAINT account_sessions_pkey PRIMARY KEY (id);

ALTER TABLE institutional_profiles
    ADD CONSTRAINT institutional_profiles_pkey PRIMARY KEY (id);

ALTER TABLE persons
    ADD CONSTRAINT persons_pkey PRIMARY KEY (id);

CREATE INDEX idx_account_session_credential ON account_sessions USING btree (account_credential_id);

CREATE INDEX idx_account_session_expires_at ON account_sessions USING btree (expires_at);

CREATE INDEX idx_account_session_revoked_at ON account_sessions USING btree (revoked_at);

ALTER TABLE account_refresh_tokens
    ADD CONSTRAINT fk45av8i0aocu7ou5e8qbhbnutu FOREIGN KEY (account_session_id) REFERENCES account_sessions(id);

ALTER TABLE account_activations
    ADD CONSTRAINT fkbbx5xy7nrc6kcyefa5254c1dr FOREIGN KEY (account_credential_id) REFERENCES account_credentials(id);

ALTER TABLE account_refresh_tokens
    ADD CONSTRAINT fkm7p40x2b39iws1wxgoqvlp6om FOREIGN KEY (replaced_by_id) REFERENCES account_refresh_tokens(id);

ALTER TABLE account_credentials
    ADD CONSTRAINT fkq1kgdym81lq5ouw626pq54uls FOREIGN KEY (institutional_profile_id) REFERENCES institutional_profiles(id);

ALTER TABLE institutional_profiles
    ADD CONSTRAINT fksbgabdsesjhk5da1m3asf5h6m FOREIGN KEY (person_id) REFERENCES persons(id);

ALTER TABLE account_sessions
    ADD CONSTRAINT fkun5c4isw2th7ben2lu7iey22 FOREIGN KEY (account_credential_id) REFERENCES account_credentials(id);
