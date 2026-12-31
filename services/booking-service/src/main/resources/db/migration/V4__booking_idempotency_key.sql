ALTER TABLE bookings ADD COLUMN idempotency_key VARCHAR(100);

-- Une cle par client : les valeurs NULL (reservations sans cle) ne se genent pas entre elles
CREATE UNIQUE INDEX uq_bookings_owner_idempotency ON bookings (owner_id, idempotency_key);