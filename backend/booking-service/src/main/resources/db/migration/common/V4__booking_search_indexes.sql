CREATE INDEX idx_bookings_tenant_created ON bookings(tenant_id, created_at, id);
CREATE INDEX idx_bookings_tenant_service_start ON bookings(tenant_id, service_id, start_at);
