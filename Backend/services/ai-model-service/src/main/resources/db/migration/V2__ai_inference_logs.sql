create table if not exists ai_inference_logs (
    id uuid primary key,
    assessment_id uuid not null,
    child_age_months integer,
    language varchar(16) not null default 'en',
    served_by_model_tag varchar(120) not null,
    used_ollama boolean not null default false,
    latency_ms bigint not null default 0,
    predicted_category varchar(40) not null,
    confidence double precision not null default 0.0,
    asd_rating double precision not null default 0.0,
    adhd_rating double precision not null default 0.0,
    asd_adhd_rating double precision not null default 0.0,
    normal_rating double precision not null default 0.0,
    prompt_input text not null,
    qwen_thinking text,
    qwen_raw_output text,
    rationale text,
    created_at timestamp with time zone not null default now()
);

create index if not exists idx_ai_inference_logs_created_at on ai_inference_logs (created_at desc);
create index if not exists idx_ai_inference_logs_assessment on ai_inference_logs (assessment_id);
