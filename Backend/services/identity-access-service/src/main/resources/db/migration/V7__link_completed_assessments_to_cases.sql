alter table child_assessments
    add column case_id uuid,
    add column case_reference varchar(40);

create index child_assessments_case_id on child_assessments(case_id);
