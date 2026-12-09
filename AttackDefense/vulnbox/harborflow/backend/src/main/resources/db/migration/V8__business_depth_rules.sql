ALTER TABLE vessels
    ADD COLUMN deadweight NUMERIC(14, 3),
    ADD COLUMN cargo_capacity NUMERIC(14, 3),
    ADD COLUMN max_draft NUMERIC(8, 3);

ALTER TABLE ports
    ADD COLUMN max_draft NUMERIC(8, 3);

ALTER TABLE cargo_orders
    ADD COLUMN volume NUMERIC(14, 3),
    ADD COLUMN quoted_price NUMERIC(14, 2),
    ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    ADD COLUMN hazardous_class VARCHAR(32);

ALTER TABLE crew_members
    ADD COLUMN certificate_expires_at TIMESTAMPTZ;

CREATE INDEX idx_cargo_orders_voyage ON cargo_orders(voyage_id);
CREATE INDEX idx_crew_assignments_member_status ON crew_assignments(crew_member_id, status);

