-- Manual noise-refresh requests (#866): when an admin last asked for a fresh draw per release key.
-- Keyed by release key only - never by raw counts - so requests carry no data-linked state. No
-- foreign keys on purpose: the release decision must survive check and report deletion.
CREATE TABLE noise_refresh_request
(
    release_key  VARCHAR(255) PRIMARY KEY,
    requested_at TIMESTAMP NOT NULL
);

-- Admin-configurable period after which a published value gets a scheduled fresh draw.
INSERT INTO settings (setting_name, setting_value)
VALUES ('noiseRefreshPeriodDays', '90');
