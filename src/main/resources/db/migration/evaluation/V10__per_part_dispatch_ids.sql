-- Each part of a final evaluation goes out under its own dispatcher id, so re-evaluating one part gives it a new id and
-- late events of the earlier run are ignored. Existing evaluations keep their id for both parts, as they were dispatched.

ALTER TABLE evaluations
    ADD COLUMN test_case_dispatch_id VARCHAR(255),
    ADD COLUMN criteria_dispatch_id  VARCHAR(255);

UPDATE evaluations SET test_case_dispatch_id = id, criteria_dispatch_id = id;

ALTER TABLE evaluations
    ALTER COLUMN test_case_dispatch_id SET NOT NULL,
    ALTER COLUMN criteria_dispatch_id SET NOT NULL;

CREATE UNIQUE INDEX uk_evaluations_test_case_dispatch_id ON evaluations (test_case_dispatch_id);
CREATE UNIQUE INDEX uk_evaluations_criteria_dispatch_id ON evaluations (criteria_dispatch_id);
