INSERT INTO tenants (id, name, timezone) VALUES
    ('11111111-1111-1111-1111-111111111111', 'Happy Paws', 'America/New_York'),
    ('22222222-2222-2222-2222-222222222222', 'Paws & Play', 'America/Los_Angeles');

INSERT INTO users (id, tenant_id, okta_subject, email, full_name, role, status) VALUES
    ('11111111-0000-0000-0000-000000000001', '11111111-1111-1111-1111-111111111111', 'okta|happypaws-admin', 'admin@happypaws.test', 'Happy Paws Admin', 'TENANT_ADMIN', 'ACTIVE'),
    ('11111111-0000-0000-0000-000000000002', '11111111-1111-1111-1111-111111111111', 'okta|happypaws-staff', 'staff@happypaws.test', 'Alice Groomer', 'STAFF', 'ACTIVE'),
    ('22222222-0000-0000-0000-000000000001', '22222222-2222-2222-2222-222222222222', 'okta|pawsplay-admin', 'admin@pawsplay.test', 'Paws & Play Admin', 'TENANT_ADMIN', 'ACTIVE');
