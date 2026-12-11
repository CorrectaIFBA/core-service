-- Drops the blank lines before and after the code of every saved draft, as DraftService now does on save.
-- The LLM counts lines from the first one with text, so drafts that started with blank lines got evidence
-- positions a few lines off. Trailing blank lines never move a position.

UPDATE assessment_question_draft_revisions
SET source_code = regexp_replace(regexp_replace(source_code, '^([ \t]*\r?\n)+', ''), '(\r?\n[ \t]*)+$', '')
WHERE source_code ~ '^[ \t]*\r?\n' OR source_code ~ '\r?\n[ \t]*$';
