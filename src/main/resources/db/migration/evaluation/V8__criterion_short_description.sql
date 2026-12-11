-- The LLM gateway now sends its reading of each criterion in up to 10 words.

ALTER TABLE criterion_results
    ADD COLUMN short_description TEXT;
