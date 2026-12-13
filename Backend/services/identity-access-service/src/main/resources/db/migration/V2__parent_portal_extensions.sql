-- Phase 9B: Parent portal extensions

-- 1. Add contact info and preferred language to application_profiles
alter table application_profiles
    add column if not exists phone_number varchar(40),
    add column if not exists preferred_language varchar(12) not null default 'en';

-- 2. Add title and content to consent_versions
alter table consent_versions
    add column if not exists title varchar(200),
    add column if not exists content text;

-- 3. Child assessments table linking children to questionnaire conversations
create table if not exists child_assessments (
    id uuid primary key,
    child_profile_id uuid not null references child_profiles(id),
    caregiver_profile_id uuid not null references application_profiles(id),
    conversation_id uuid not null,
    assessment_id uuid,
    status varchar(40) not null default 'ACTIVE',
    started_at timestamptz not null,
    completed_at timestamptz,
    updated_at timestamptz not null
);

create index if not exists idx_child_assessments_child on child_assessments(child_profile_id);
create index if not exists idx_child_assessments_caregiver on child_assessments(caregiver_profile_id);
create index if not exists idx_child_assessments_conversation on child_assessments(conversation_id);

-- 4. Seed initial active development consent version
insert into consent_versions (id, code, version, title, content, text_sha256, effective_at, retired_at)
values (
    'a1b2c3d4-e5f6-7890-abcd-ef1234567890',
    'CAREGIVER_DATA_COLLECTION_DEV_V1',
    1,
    'Caregiver Developmental Questionnaire Consent (Development Draft)',
    'PURPOSE OF DATA COLLECTION:
NeuroDetect collects caregiver-reported developmental and behavioural observations solely to assist in early developmental screening and questionnaire routing.

INTENDED PROCESSING AND CLINICAL ACCESS:
Your answers are processed locally using assistive AI tools (including speech-to-text and language interpretation) to map observations to validated questionnaire domains. No audio or identifying clinical information is shared with unauthorized third parties or cloud AI providers. Only approved clinicians assigned to your case may review submitted responses.

RETENTION AND WITHDRAWAL:
You have the right to withdraw this consent at any time from the parent portal. Withdrawing consent immediately prevents any new assessment data collection for this child. Historical records collected prior to withdrawal are retained securely for clinical integrity and audit purposes according to data retention policies.

THIS FORM IS A SYNTHETIC DEVELOPMENT TEMPLATE AND DOES NOT CONSTITUTE FINAL LEGAL ADVICE.',
    'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855',
    now(),
    null
) on conflict (code, version) do update
set title = excluded.title, content = excluded.content;
