-- Two rules about what students see of their grades.
-- show_testcase_scoring_only_after_grading: the test case score stays hidden until every question has a grade.
-- show_assigned_grades: students see the grades and comments faculty gave them.
-- Existing assessments keep the behaviour they had: test case score not held back, grades shown.

ALTER TABLE assessment_parameters
    ADD COLUMN IF NOT EXISTS show_testcase_scoring_only_after_grading BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE assessment_parameters
    ADD COLUMN IF NOT EXISTS show_assigned_grades BOOLEAN NOT NULL DEFAULT TRUE;
