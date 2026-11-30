-- Append-only ledger of published noisy values, keyed by query hash; no foreign keys on purpose:
-- deleting reports or checks must never remove the noise history.
CREATE TABLE noise_ledger
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    metric_key     VARCHAR(255) NOT NULL,
    stratum        VARCHAR(255),
    raw_value      INTEGER      NOT NULL,
    released_value REAL         NOT NULL,
    epsilon        REAL,
    sensitivity    INTEGER      NOT NULL,
    mechanism      VARCHAR(32),
    drawn_at       TIMESTAMP    NOT NULL,
    report_id      INTEGER
);

CREATE INDEX idx_noise_ledger_metric_key ON noise_ledger (metric_key);
