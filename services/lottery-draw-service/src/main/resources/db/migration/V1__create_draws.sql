CREATE TABLE lottery_draws (
    id BINARY(16) NOT NULL PRIMARY KEY,
    event_id BINARY(16) NOT NULL,
    executed_by VARCHAR(255) NOT NULL,
    executed_at DATETIME(6) NOT NULL,
    eligible_ticket_count INT NOT NULL,
    winner_count INT NOT NULL,
    status VARCHAR(255) NOT NULL,
    CONSTRAINT uk_draw_event UNIQUE (event_id)
) ENGINE=InnoDB;

CREATE TABLE draw_winners (
    id BINARY(16) NOT NULL PRIMARY KEY,
    draw_id BINARY(16) NOT NULL,
    ticket_id BINARY(16) NOT NULL,
    selection_order INT NOT NULL,
    CONSTRAINT fk_draw_winner_draw FOREIGN KEY (draw_id) REFERENCES lottery_draws (id),
    CONSTRAINT uk_draw_ticket UNIQUE (draw_id, ticket_id),
    CONSTRAINT uk_draw_selection_order UNIQUE (draw_id, selection_order)
) ENGINE=InnoDB;
