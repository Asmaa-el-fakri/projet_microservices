ALTER TABLE bookings ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE INDEX idx_bookings_status_created ON bookings (status, created_at);