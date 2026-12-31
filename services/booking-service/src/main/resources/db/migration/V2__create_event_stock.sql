CREATE TABLE event_stock (
                             event_id  BIGINT  PRIMARY KEY,
                             reserved  INTEGER NOT NULL CHECK (reserved >= 0)
);

INSERT INTO event_stock (event_id, reserved)
SELECT event_id, CAST(SUM(quantity) AS INTEGER)
FROM bookings
WHERE status IN ('PENDING_PAYMENT', 'CONFIRMED')
GROUP BY event_id;