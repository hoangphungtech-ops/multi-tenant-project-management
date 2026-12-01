-- Add optional project scoping on export jobs and create a non-owner runtime DB role
-- so application transactions never bypass Row-Level Security.
ALTER TABLE export_jobs
    ADD COLUMN IF NOT EXISTS project_id UUID REFERENCES workspaces(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_export_tenant_project ON export_jobs(tenant_id, project_id);

-- Allow /me lookup of caller's own active memberships while keeping tenant_memberships RLS active.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public'
          AND tablename = 'tenant_memberships'
          AND policyname = 'tenant_memberships_self_select'
    ) THEN
        CREATE POLICY tenant_memberships_self_select ON tenant_memberships
            FOR SELECT
            USING (
                user_id IN (
                    SELECT u.id FROM users u
                    WHERE u.entra_object_id = NULLIF(current_setting('app.user_sub', true), '')
                )
            );
    END IF;
END
$$;

-- Create non-owner, non-bypassrls runtime role and grant current migration user ability to SET LOCAL ROLE app_runtime.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'app_runtime') THEN
        CREATE ROLE app_runtime NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
    END IF;
    EXECUTE format('GRANT app_runtime TO %I', current_user);
END
$$;

GRANT USAGE ON SCHEMA public TO app_runtime;
GRANT SELECT, INSERT, UPDATE, DELETE
    ON tenants, users, tenant_memberships, workspaces, tasks, audit_events, export_jobs
    TO app_runtime;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO app_runtime;
