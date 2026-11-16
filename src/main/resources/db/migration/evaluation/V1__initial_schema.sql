-- Schema of every entity.

CREATE TABLE evaluations (
    id         VARCHAR(255)                NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT evaluations_pkey PRIMARY KEY (id)
);
