-- Phase 10A: Case Management Service Schema

create table cases (
    id uuid primary key,
    case_reference varchar(64) not null unique,
    assessment_id uuid not null unique,
    submission_reference varchar(128) not null,
    child_reference uuid not null,
    caregiver_reference varchar(128) not null,
    status varchar(40) not null check (status in ('SUBMITTED', 'AWAITING_ASSIGNMENT', 'ASSIGNED', 'UNDER_REVIEW', 'REVIEW_COMPLETED', 'CLOSED')),
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null default 0
);

create index idx_cases_child on cases (child_reference);
create index idx_cases_caregiver on cases (caregiver_reference);
create index idx_cases_status on cases (status);
create index idx_cases_created_at on cases (created_at desc);

create table case_status_history (
    id uuid primary key,
    case_id uuid not null references cases(id) on delete cascade,
    previous_status varchar(40),
    new_status varchar(40) not null check (new_status in ('SUBMITTED', 'AWAITING_ASSIGNMENT', 'ASSIGNED', 'UNDER_REVIEW', 'REVIEW_COMPLETED', 'CLOSED')),
    actor_reference varchar(128) not null,
    reason text,
    created_at timestamptz not null
);

create index idx_case_history_case on case_status_history (case_id, created_at asc);
