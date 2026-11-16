-- Schema of every entity as of the move to Flyway (core-service).
--
-- identity-service had no Flyway: Hibernate's ddl-auto=update built its tables, and
-- db/postgresql/schema.sql fixed legacy columns on every startup (now V2).
-- Every statement is guarded: a fresh schema gets the full schema, an existing one
-- only what it lacks. Flyway baselines existing schemas at version 0, so this script
-- runs on both. Constraint names are the ones Hibernate generated.

CREATE TABLE IF NOT EXISTS persons (
    id              VARCHAR(255)                NOT NULL,
    active          BOOLEAN                     NOT NULL,
    created_at      TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    document_number VARCHAR(255)                NOT NULL,
    legal_name      VARCHAR(255)                NOT NULL,
    social_name     VARCHAR(255),
    CONSTRAINT persons_pkey PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS institutional_profiles (
    id         VARCHAR(255)                NOT NULL,
    active     BOOLEAN                     NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    state      VARCHAR(20)                 NOT NULL,
    type       VARCHAR(20)                 NOT NULL,
    email      VARCHAR(255)                NOT NULL,
    person_id  VARCHAR(255)                NOT NULL,
    CONSTRAINT institutional_profiles_pkey PRIMARY KEY (id),
    CONSTRAINT institutional_profiles_state_check CHECK (state IN ('PENDING', 'ACTIVE', 'INACTIVE')),
    CONSTRAINT institutional_profiles_type_check CHECK (type IN ('FACULTY', 'STUDENT', 'STAFF')),
    CONSTRAINT fksbgabdsesjhk5da1m3asf5h6m FOREIGN KEY (person_id) REFERENCES persons (id)
);

CREATE TABLE IF NOT EXISTS account_credentials (
    id                       VARCHAR(255)                NOT NULL,
    active                   BOOLEAN                     NOT NULL,
    created_at               TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at               TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    institutional_profile_id VARCHAR(255)                NOT NULL,
    login                    VARCHAR(255)                NOT NULL,
    password                 VARCHAR(255),
    CONSTRAINT account_credentials_pkey PRIMARY KEY (id),
    CONSTRAINT account_credentials_institutional_profile_id_key UNIQUE (institutional_profile_id),
    CONSTRAINT fkq1kgdym81lq5ouw626pq54uls FOREIGN KEY (institutional_profile_id) REFERENCES institutional_profiles (id)
);

CREATE TABLE IF NOT EXISTS account_activations (
    id                    VARCHAR(255)                NOT NULL,
    consumed_at           TIMESTAMP(6) WITH TIME ZONE,
    created_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    expires_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    account_credential_id VARCHAR(255)                NOT NULL,
    token_hash            VARCHAR(255)                NOT NULL,
    CONSTRAINT account_activations_pkey PRIMARY KEY (id),
    CONSTRAINT fkbbx5xy7nrc6kcyefa5254c1dr FOREIGN KEY (account_credential_id) REFERENCES account_credentials (id)
);

CREATE TABLE IF NOT EXISTS account_sessions (
    id                    VARCHAR(255)                NOT NULL,
    country_code          VARCHAR(2),
    created_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    expires_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    last_seen_at          TIMESTAMP(6) WITH TIME ZONE,
    revoked_at            TIMESTAMP(6) WITH TIME ZONE,
    updated_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    ip_address            VARCHAR(45),
    device_type           VARCHAR(50),
    browser               VARCHAR(100),
    city                  VARCHAR(100),
    operating_system      VARCHAR(100),
    region                VARCHAR(100),
    device_name           VARCHAR(150),
    user_agent            VARCHAR(1024),
    account_credential_id VARCHAR(255)                NOT NULL,
    revocation_reason     VARCHAR(255),
    CONSTRAINT account_sessions_pkey PRIMARY KEY (id),
    CONSTRAINT fkun5c4isw2th7ben2lu7iey22 FOREIGN KEY (account_credential_id) REFERENCES account_credentials (id)
);

CREATE INDEX IF NOT EXISTS idx_account_session_credential ON account_sessions (account_credential_id);
CREATE INDEX IF NOT EXISTS idx_account_session_expires_at ON account_sessions (expires_at);
CREATE INDEX IF NOT EXISTS idx_account_session_revoked_at ON account_sessions (revoked_at);

CREATE TABLE IF NOT EXISTS account_refresh_tokens (
    id                 VARCHAR(255)                NOT NULL,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    expires_at         TIMESTAMP(6) WITH TIME ZONE,
    revoked_at         TIMESTAMP(6) WITH TIME ZONE,
    used_at            TIMESTAMP(6) WITH TIME ZONE,
    account_session_id VARCHAR(255)                NOT NULL,
    replaced_by_id     VARCHAR(255),
    token_hash         VARCHAR(255)                NOT NULL,
    CONSTRAINT account_refresh_tokens_pkey PRIMARY KEY (id),
    CONSTRAINT account_refresh_tokens_replaced_by_id_key UNIQUE (replaced_by_id),
    CONSTRAINT fk45av8i0aocu7ou5e8qbhbnutu FOREIGN KEY (account_session_id) REFERENCES account_sessions (id),
    CONSTRAINT fkm7p40x2b39iws1wxgoqvlp6om FOREIGN KEY (replaced_by_id) REFERENCES account_refresh_tokens (id)
);
