-- The LLM gateway numbers its events apart from evaluation-worker, so the criteria part
-- keeps its own last applied sequence number and its own error message.

ALTER TABLE evaluations
    ADD COLUMN criteria_last_sequence_number BIGINT,
    ADD COLUMN criteria_error_message        TEXT;
