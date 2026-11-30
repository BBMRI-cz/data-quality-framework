ALTER TABLE report
    ADD COLUMN agent_version                      TEXT,
    ADD COLUMN privacy_mechanism                  TEXT,
    ADD COLUMN privacy_epsilon                    DOUBLE PRECISION,
    ADD COLUMN privacy_delta                      DOUBLE PRECISION,
    ADD COLUMN privacy_min_threshold              INTEGER,
    ADD COLUMN privacy_check_results_epsilon      DOUBLE PRECISION,
    ADD COLUMN privacy_entity_total_epsilon       DOUBLE PRECISION,
    ADD COLUMN privacy_entity_total_mechanism     TEXT,
    ADD COLUMN privacy_result_sensitivity         INTEGER,
    ADD COLUMN privacy_patient_total_sensitivity  INTEGER,
    ADD COLUMN privacy_sample_total_sensitivity   INTEGER;
