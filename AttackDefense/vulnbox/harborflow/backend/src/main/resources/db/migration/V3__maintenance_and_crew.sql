CREATE TABLE maintenance_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    vessel_id UUID NOT NULL REFERENCES vessels(id),
    event_type VARCHAR(80) NOT NULL,
    scheduled_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    status VARCHAR(32) NOT NULL DEFAULT 'SCHEDULED',
    notes TEXT,
    created_by UUID,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE crew_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    full_name VARCHAR(160) NOT NULL,
    rank_code VARCHAR(80) NOT NULL,
    email VARCHAR(160),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE crew_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    crew_member_id UUID NOT NULL REFERENCES crew_members(id),
    vessel_id UUID NOT NULL REFERENCES vessels(id),
    assigned_from TIMESTAMPTZ NOT NULL,
    assigned_until TIMESTAMPTZ,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_maintenance_events_org ON maintenance_events(organization_id);
CREATE INDEX idx_maintenance_events_vessel ON maintenance_events(vessel_id);
CREATE INDEX idx_crew_members_org ON crew_members(organization_id);
CREATE INDEX idx_crew_assignments_org ON crew_assignments(organization_id);
CREATE INDEX idx_crew_assignments_vessel ON crew_assignments(vessel_id);
