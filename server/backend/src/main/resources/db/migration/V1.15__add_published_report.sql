-- Frozen public snapshot of a report.
CREATE TABLE published_report
(
    report_id    TEXT PRIMARY KEY,
    turtle       TEXT        NOT NULL,
    html         TEXT        NOT NULL,
    sha256       TEXT        NOT NULL,
    published_at timestamptz NOT NULL,
    published_by TEXT        NOT NULL
);
