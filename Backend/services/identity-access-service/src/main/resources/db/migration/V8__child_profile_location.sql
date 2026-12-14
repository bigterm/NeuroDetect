alter table child_profiles
    add column if not exists state varchar(80),
    add column if not exists district varchar(120);
