-- Criterion results copy the criterion title at dispatch, as they copy the description.
-- The LLM no longer writes a reading of the criterion (short_description, added by V8) nor a
-- comment per criterion: the evidences carry the analysis. The comment column keeps the
-- comments already written, but core-service no longer reads or writes it.
--
-- Runs after assessment V15 (ModuleFlywayConfig.MODULE_SCHEMAS order), so the criterion titles exist.

ALTER TABLE criterion_results
    DROP COLUMN short_description,
    ADD COLUMN title TEXT;

UPDATE criterion_results AS result
SET title = criterion.title
FROM assessment.assessment_question_criteria AS criterion
WHERE criterion.id = result.criterion_id;

UPDATE criterion_results
SET title = array_to_string((regexp_split_to_array(trim(description), '\s+'))[1:10], ' ')
WHERE title IS NULL;

ALTER TABLE criterion_results
    ALTER COLUMN title SET NOT NULL;
