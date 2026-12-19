CREATE TABLE services (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    name VARCHAR(120) NOT NULL,
    description TEXT,
    category VARCHAR(80) NOT NULL,
    duration_minutes INT NOT NULL CHECK (duration_minutes > 0),
    price NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE staff (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    user_id UUID,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(255),
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE service_staff (
    tenant_id UUID NOT NULL,
    service_id UUID NOT NULL REFERENCES services(id),
    staff_id UUID NOT NULL REFERENCES staff(id),
    PRIMARY KEY (service_id, staff_id)
);

CREATE TABLE staff_availability (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    staff_id UUID NOT NULL REFERENCES staff(id),
    day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    type VARCHAR(16) NOT NULL CHECK (type IN ('WORKING', 'BREAK', 'UNAVAILABLE')),
    CHECK (start_time < end_time)
);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_services_tenant_status ON services(tenant_id, status);
CREATE INDEX idx_staff_tenant_status ON staff(tenant_id, status);
CREATE INDEX idx_service_staff_tenant ON service_staff(tenant_id, service_id);
CREATE INDEX idx_staff_avail_lookup ON staff_availability(tenant_id, staff_id, day_of_week);
CREATE INDEX idx_outbox_pending ON outbox_events(status, created_at);
