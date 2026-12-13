-- Phase 9 Remediation: Enforce partial unique index for active doctor-child case assignments
CREATE UNIQUE INDEX IF NOT EXISTS uq_active_case_grant
ON case_access_grants (child_profile_id, doctor_profile_id)
WHERE revoked_at IS NULL;
