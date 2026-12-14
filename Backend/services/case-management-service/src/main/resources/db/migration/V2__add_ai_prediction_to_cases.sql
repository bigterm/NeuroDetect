alter table cases
    add column if not exists ai_predicted_category varchar(40),
    add column if not exists ai_confidence double precision,
    add column if not exists asd_rating double precision,
    add column if not exists adhd_rating double precision,
    add column if not exists asd_adhd_rating double precision,
    add column if not exists normal_rating double precision;
