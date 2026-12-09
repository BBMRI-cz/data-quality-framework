-- Whether a report was generated for the central servers (NULL = generated before this setting existed).
ALTER TABLE report ADD COLUMN send_to_servers BOOLEAN;
-- When the report was first delivered to a central server (NULL = never delivered).
ALTER TABLE report ADD COLUMN shared_at TIMESTAMP;

INSERT INTO settings (setting_name, setting_value)
VALUES ('automaticReporting', 'true');
