-- A reservation whose payment proof is under organizer review stops expiring until it is confirmed or released.
ALTER TABLE ticket_reservations ADD COLUMN review_hold BOOLEAN NOT NULL DEFAULT FALSE;
