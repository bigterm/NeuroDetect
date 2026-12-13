create table application_profiles (
    id uuid primary key,
    keycloak_subject varchar(128) not null unique,
    email varchar(320),
    display_name varchar(160),
    account_type varchar(20) not null check (account_type in ('PARENT','DOCTOR','ADMIN')),
    doctor_verification_status varchar(20) not null default 'NOT_APPLICABLE'
        check (doctor_verification_status in ('NOT_APPLICABLE','PENDING','APPROVED','REJECTED')),
    active boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null
);

create table child_profiles (
    id uuid primary key,
    display_name varchar(160) not null,
    birth_date date,
    active boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null
);

create table caregiver_child_relationships (
    caregiver_profile_id uuid not null references application_profiles(id),
    child_profile_id uuid not null references child_profiles(id),
    relationship_type varchar(40) not null,
    active boolean not null default true,
    created_at timestamptz not null,
    primary key (caregiver_profile_id, child_profile_id)
);

create table consent_versions (
    id uuid primary key,
    code varchar(80) not null,
    version integer not null check (version > 0),
    text_sha256 varchar(64) not null,
    effective_at timestamptz not null,
    retired_at timestamptz,
    unique (code, version)
);

create table consent_records (
    id uuid primary key,
    child_profile_id uuid not null references child_profiles(id),
    caregiver_profile_id uuid not null references application_profiles(id),
    consent_version_id uuid not null references consent_versions(id),
    doctor_profile_id uuid references application_profiles(id),
    granted_at timestamptz not null,
    revoked_at timestamptz
);

create table case_access_grants (
    id uuid primary key,
    child_profile_id uuid not null references child_profiles(id),
    doctor_profile_id uuid not null references application_profiles(id),
    granted_by_profile_id uuid not null references application_profiles(id),
    permission varchar(40) not null check (permission in ('VIEW_CASE','REVIEW_ASSESSMENT')),
    granted_at timestamptz not null,
    expires_at timestamptz,
    revoked_at timestamptz
);
create index case_grants_lookup on case_access_grants (child_profile_id, doctor_profile_id, permission);

create table security_audit_events (
    id uuid primary key,
    occurred_at timestamptz not null,
    actor_subject varchar(128) not null,
    event_type varchar(80) not null,
    target_type varchar(80),
    target_id varchar(160),
    outcome varchar(20) not null,
    correlation_id varchar(128),
    details jsonb not null default '{}'::jsonb
);
create index audit_event_time on security_audit_events (occurred_at desc);

create table bff_sessions (
    session_hash varchar(64) primary key,
    subject varchar(128) not null,
    encrypted_access_token text not null,
    encrypted_refresh_token text,
    encrypted_id_token text,
    access_token_expires_at timestamptz not null,
    session_expires_at timestamptz not null,
    created_at timestamptz not null,
    last_seen_at timestamptz not null
);
create index bff_sessions_expiry on bff_sessions (session_expires_at);
