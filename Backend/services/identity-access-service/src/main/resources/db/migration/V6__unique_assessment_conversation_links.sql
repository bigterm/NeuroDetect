create unique index if not exists uq_child_assessments_assessment
    on child_assessments(assessment_id)
    where assessment_id is not null;

create unique index if not exists uq_child_assessments_conversation
    on child_assessments(conversation_id);
