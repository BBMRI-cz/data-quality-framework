-- Append-only ledger of published noisy values, keyed by release key (query hash or fixed total
-- name); no foreign keys on purpose: deleting reports or checks must never remove the noise history.
CREATE TABLE noise_ledger
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    release_key    VARCHAR(255) NOT NULL,
    raw_value      INTEGER      NOT NULL,
    released_value REAL         NOT NULL,
    epsilon        REAL,
    sensitivity    INTEGER      NOT NULL,
    mechanism      VARCHAR(32),
    drawn_at       TIMESTAMP    NOT NULL,
    report_id      INTEGER
);

CREATE INDEX idx_noise_ledger_release_key ON noise_ledger (release_key);
