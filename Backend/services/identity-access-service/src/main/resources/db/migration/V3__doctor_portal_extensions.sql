-- Phase 9C: Doctor portal extensions

-- 1. Update doctor_verification_status constraint to support SUSPENDED
alter table application_profiles
    drop constraint if exists application_profiles_doctor_verification_status_check;

alter table application_profiles
    add constraint application_profiles_doctor_verification_status_check
    check (doctor_verification_status in ('NOT_APPLICABLE','PENDING','APPROVED','REJECTED','SUSPENDED'));

-- 2. Add doctor professional credentials and verification metadata
alter table application_profiles
    add column if not exists medical_registration_number varchar(80),
    add column if not exists specialty varchar(120),
    add column if not exists hospital_affiliation varchar(200),
    add column if not exists verification_submitted_at timestamptz,
    add column if not exists verification_reviewed_at timestamptz,
    add column if not exists verification_notes text;

-- 3. Add assessment_id and review_status to case_access_grants
alter table case_access_grants
    add column if not exists assessment_id uuid,
    add column if not exists review_status varchar(40) not null default 'AWAITING_REVIEW';
