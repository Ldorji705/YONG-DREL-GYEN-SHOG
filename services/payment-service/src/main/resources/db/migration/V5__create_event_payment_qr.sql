CREATE TABLE event_payment_qr (
    event_id BINARY(16) NOT NULL PRIMARY KEY,
    image_png MEDIUMBLOB NOT NULL
) ENGINE=InnoDB;
