CREATE OR REPLACE FUNCTION prevent_submitted_assessment_child_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    old_assessment_submitted BOOLEAN := FALSE;
    new_assessment_submitted BOOLEAN := FALSE;
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        SELECT status = 'SUBMITTED'
          INTO old_assessment_submitted
          FROM assessments
         WHERE id = OLD.assessment_id;
    END IF;

    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        SELECT status = 'SUBMITTED'
          INTO new_assessment_submitted
          FROM assessments
         WHERE id = NEW.assessment_id;
    END IF;

    IF COALESCE(old_assessment_submitted, FALSE)
        OR COALESCE(new_assessment_submitted, FALSE) THEN
        RAISE EXCEPTION 'Data belonging to a submitted assessment is immutable';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_protect_submitted_presenting_concerns
BEFORE INSERT OR UPDATE OR DELETE ON assessment_presenting_concerns
FOR EACH ROW EXECUTE FUNCTION prevent_submitted_assessment_child_mutation();

CREATE TRIGGER trg_protect_submitted_questionnaire_versions
BEFORE INSERT OR UPDATE OR DELETE ON assessment_questionnaire_versions
FOR EACH ROW EXECUTE FUNCTION prevent_submitted_assessment_child_mutation();

CREATE OR REPLACE FUNCTION prevent_post_submission_state_history_insert()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    submitted BOOLEAN := FALSE;
    submission_transition_exists BOOLEAN := FALSE;
BEGIN
    SELECT status = 'SUBMITTED'
      INTO submitted
      FROM assessments
     WHERE id = NEW.assessment_id;

    IF COALESCE(submitted, FALSE) THEN
        SELECT EXISTS (
            SELECT 1
              FROM assessment_state_history history
             WHERE history.assessment_id = NEW.assessment_id
               AND history.to_status = 'SUBMITTED'
        ) INTO submission_transition_exists;

        IF submission_transition_exists
            OR NEW.to_status <> 'SUBMITTED'
            OR NEW.reason_code <> 'ASSESSMENT_SUBMITTED' THEN
            RAISE EXCEPTION 'State history cannot be appended after assessment submission';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_protect_post_submission_state_history
BEFORE INSERT ON assessment_state_history
FOR EACH ROW EXECUTE FUNCTION prevent_post_submission_state_history_insert();

CREATE OR REPLACE FUNCTION require_submitted_assessment_snapshot()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    submitted BOOLEAN := FALSE;
BEGIN
    SELECT status = 'SUBMITTED'
      INTO submitted
      FROM assessments
     WHERE id = NEW.assessment_id;

    IF NOT COALESCE(submitted, FALSE) THEN
        RAISE EXCEPTION 'Assessment snapshots may only be created after submission';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_require_submitted_assessment_snapshot
BEFORE INSERT ON assessment_snapshots
FOR EACH ROW EXECUTE FUNCTION require_submitted_assessment_snapshot();
