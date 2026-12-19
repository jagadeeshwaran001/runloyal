-- Date-specific availability changes layered on top of the weekly staff_availability rules.
-- Effective availability for a date = weekly windows for its weekday + overrides for that date.
CREATE TABLE staff_availability_override (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    staff_id UUID NOT NULL REFERENCES staff(id),
    override_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    type VARCHAR(16) NOT NULL CHECK (type IN ('WORKING', 'BREAK', 'UNAVAILABLE')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (start_time < end_time)
);

CREATE INDEX idx_staff_avail_override_lookup ON staff_availability_override(tenant_id, staff_id, override_date);
