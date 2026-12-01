-- Repeatable, idempotent development seed (3 organizations, 5 users/org, 2 projects/org, 20 tasks/org = 60 tasks).
-- Preserves 11111111-1111-1111-1111-111111111111 and demo-owner for existing local & k6 tests.

INSERT INTO tenants (id, name) VALUES
  ('11111111-1111-1111-1111-111111111111', 'Demo Tenant (Org A)'),
  ('11111111-1111-1111-1111-222222222222', 'Beta Logistics (Org B)'),
  ('11111111-1111-1111-1111-333333333333', 'Gamma FinTech (Org C)')
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name;

INSERT INTO users (id, entra_object_id, email, display_name) VALUES
  ('22222222-2222-2222-2222-222222222222', 'demo-owner',      'owner@orga.example.local',   'Org A Owner'),
  ('22222222-2222-2222-2222-222222222223', 'orga-member-1',   'member1@orga.example.local', 'Org A Member 1'),
  ('22222222-2222-2222-2222-222222222224', 'orga-member-2',   'member2@orga.example.local', 'Org A Member 2'),
  ('22222222-2222-2222-2222-222222222225', 'orga-user-x',     'userx@orga.example.local',   'Org A User X'),
  ('22222222-2222-2222-2222-222222222226', 'orga-guest',      'guest@orga.example.local',   'Org A Guest'),
  ('33333333-3333-3333-3333-333333333331', 'orgb-owner',      'owner@orgb.example.local',   'Org B Owner'),
  ('33333333-3333-3333-3333-333333333332', 'orgb-member-1',   'member1@orgb.example.local', 'Org B Member 1'),
  ('33333333-3333-3333-3333-333333333333', 'orgb-member-2',   'member2@orgb.example.local', 'Org B Member 2'),
  ('33333333-3333-3333-3333-333333333334', 'orgb-member-3',   'member3@orgb.example.local', 'Org B Member 3'),
  ('33333333-3333-3333-3333-333333333335', 'orgb-guest',      'guest@orgb.example.local',   'Org B Guest'),
  ('44444444-4444-4444-4444-444444444441', 'orgc-owner',      'owner@orgc.example.local',   'Org C Owner'),
  ('44444444-4444-4444-4444-444444444442', 'orgc-member-1',   'member1@orgc.example.local', 'Org C Member 1'),
  ('44444444-4444-4444-4444-444444444443', 'orgc-member-2',   'member2@orgc.example.local', 'Org C Member 2'),
  ('44444444-4444-4444-4444-444444444444', 'orgc-member-3',   'member3@orgc.example.local', 'Org C Member 3'),
  ('44444444-4444-4444-4444-444444444445', 'orgc-guest',      'guest@orgc.example.local',   'Org C Guest')
ON CONFLICT (entra_object_id) DO UPDATE
SET email = EXCLUDED.email, display_name = EXCLUDED.display_name;

INSERT INTO tenant_memberships (tenant_id, user_id, role, status) VALUES
  ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222222', 'OWNER',  'ACTIVE'),
  ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222223', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222224', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222225', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222226', 'GUEST',  'ACTIVE'),
  ('11111111-1111-1111-1111-222222222222', '22222222-2222-2222-2222-222222222223', 'GUEST',  'ACTIVE'),
  ('11111111-1111-1111-1111-222222222222', '33333333-3333-3333-3333-333333333331', 'OWNER',  'ACTIVE'),
  ('11111111-1111-1111-1111-222222222222', '33333333-3333-3333-3333-333333333332', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-222222222222', '33333333-3333-3333-3333-333333333333', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-222222222222', '33333333-3333-3333-3333-333333333334', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-222222222222', '33333333-3333-3333-3333-333333333335', 'GUEST',  'ACTIVE'),
  ('11111111-1111-1111-1111-333333333333', '44444444-4444-4444-4444-444444444441', 'OWNER',  'ACTIVE'),
  ('11111111-1111-1111-1111-333333333333', '44444444-4444-4444-4444-444444444442', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-333333333333', '44444444-4444-4444-4444-444444444443', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-333333333333', '44444444-4444-4444-4444-444444444444', 'MEMBER', 'ACTIVE'),
  ('11111111-1111-1111-1111-333333333333', '44444444-4444-4444-4444-444444444445', 'GUEST',  'ACTIVE')
ON CONFLICT (tenant_id, user_id) DO UPDATE
SET role = EXCLUDED.role, status = EXCLUDED.status;

-- 2 Workspaces (Projects) per Organization
INSERT INTO workspaces (id, tenant_id, name, description, created_by) VALUES
  ('a1000000-0000-0000-0000-000000000001', '11111111-1111-1111-1111-111111111111', 'Project 1 of A', 'Seed project 1 for Org A', '22222222-2222-2222-2222-222222222222'),
  ('a1000000-0000-0000-0000-000000000002', '11111111-1111-1111-1111-111111111111', 'Project 2 of A', 'Seed project 2 for Org A', '22222222-2222-2222-2222-222222222222'),
  ('b1000000-0000-0000-0000-000000000001', '11111111-1111-1111-1111-222222222222', 'Project 1 of B', 'Seed project 1 for Org B', '33333333-3333-3333-3333-333333333331'),
  ('b1000000-0000-0000-0000-000000000002', '11111111-1111-1111-1111-222222222222', 'Project 2 of B', 'Seed project 2 for Org B', '33333333-3333-3333-3333-333333333331'),
  ('c1000000-0000-0000-0000-000000000001', '11111111-1111-1111-1111-333333333333', 'Project 1 of C', 'Seed project 1 for Org C', '44444444-4444-4444-4444-444444444441'),
  ('c1000000-0000-0000-0000-000000000002', '11111111-1111-1111-1111-333333333333', 'Project 2 of C', 'Seed project 2 for Org C', '44444444-4444-4444-4444-444444444441')
ON CONFLICT DO NOTHING;

-- 20 Tasks per Organization (10 tasks/project x 2 projects = 60 tasks total, idempotent)
DO $$
DECLARE
    org RECORD;
    proj_id UUID;
    task_id UUID;
    assignee UUID;
    i INT;
    statuses TEXT[] := ARRAY['TODO', 'IN_PROGRESS', 'DONE'];
    members_a UUID[] := ARRAY['22222222-2222-2222-2222-222222222223'::uuid, '22222222-2222-2222-2222-222222222224'::uuid, '22222222-2222-2222-2222-222222222225'::uuid];
    members_b UUID[] := ARRAY['33333333-3333-3333-3333-333333333332'::uuid, '33333333-3333-3333-3333-333333333333'::uuid, '33333333-3333-3333-3333-333333333334'::uuid];
    members_c UUID[] := ARRAY['44444444-4444-4444-4444-444444444442'::uuid, '44444444-4444-4444-4444-444444444443'::uuid, '44444444-4444-4444-4444-444444444444'::uuid];
    m_arr UUID[];
BEGIN
    FOR org IN SELECT * FROM (VALUES
        ('A', '11111111-1111-1111-1111-111111111111'::uuid, 'a1000000-0000-0000-0000-000000000001'::uuid, 'a1000000-0000-0000-0000-000000000002'::uuid, 'a2000000-0000-0000-0000-'),
        ('B', '11111111-1111-1111-1111-222222222222'::uuid, 'b1000000-0000-0000-0000-000000000001'::uuid, 'b1000000-0000-0000-0000-000000000002'::uuid, 'b2000000-0000-0000-0000-'),
        ('C', '11111111-1111-1111-1111-333333333333'::uuid, 'c1000000-0000-0000-0000-000000000001'::uuid, 'c1000000-0000-0000-0000-000000000002'::uuid, 'c2000000-0000-0000-0000-')
    ) AS t(code, tid, p1, p2, prefix) LOOP
        m_arr := CASE org.code WHEN 'A' THEN members_a WHEN 'B' THEN members_b ELSE members_c END;
        FOR i IN 1..20 LOOP
            proj_id := CASE WHEN i <= 10 THEN org.p1 ELSE org.p2 END;
            task_id := (org.prefix || lpad(i::text, 12, '0'))::uuid;
            assignee := m_arr[((i - 1) % 3) + 1];
            INSERT INTO tasks (id, tenant_id, workspace_id, title, description, status, assignee_user_id)
            VALUES (
                task_id,
                org.tid,
                proj_id,
                '[' || org.code || '] Task ' || i,
                'Seed task ' || i || ' of Org ' || org.code,
                statuses[((i - 1) % 3) + 1],
                assignee
            )
            ON CONFLICT (id) DO NOTHING;
        END LOOP;
    END LOOP;
END
$$;
