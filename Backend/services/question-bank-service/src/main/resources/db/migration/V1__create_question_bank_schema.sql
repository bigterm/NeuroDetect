CREATE TABLE questionnaires (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(200) NOT NULL,
    category VARCHAR(20) NOT NULL,
    respondent_type VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_questionnaires_code UNIQUE (code),
    CONSTRAINT chk_questionnaires_code_format
        CHECK (code ~ '^[A-Z][A-Z0-9_]{2,63}$'),
    CONSTRAINT chk_questionnaires_name_not_blank
        CHECK (btrim(name) <> ''),
    CONSTRAINT chk_questionnaires_category
        CHECK (category IN ('ASD', 'ADHD', 'COMBINED')),
    CONSTRAINT chk_questionnaires_respondent_type
        CHECK (respondent_type IN ('CAREGIVER'))
);

CREATE TABLE questionnaire_versions (
    id UUID PRIMARY KEY,
    questionnaire_id UUID NOT NULL,
    version_number INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ,
    notes TEXT,
    CONSTRAINT fk_questionnaire_versions_questionnaire
        FOREIGN KEY (questionnaire_id) REFERENCES questionnaires (id) ON DELETE RESTRICT,
    CONSTRAINT uq_questionnaire_versions_number
        UNIQUE (questionnaire_id, version_number),
    CONSTRAINT chk_questionnaire_versions_number_positive
        CHECK (version_number > 0),
    CONSTRAINT chk_questionnaire_versions_status
        CHECK (status IN ('DRAFT', 'IN_REVIEW', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT chk_questionnaire_versions_publication_time
        CHECK (status <> 'PUBLISHED' OR published_at IS NOT NULL),
    CONSTRAINT chk_questionnaire_versions_notes_not_blank
        CHECK (notes IS NULL OR btrim(notes) <> '')
);

CREATE UNIQUE INDEX uq_questionnaire_versions_one_published
    ON questionnaire_versions (questionnaire_id)
    WHERE status = 'PUBLISHED';

CREATE INDEX idx_questionnaire_versions_status
    ON questionnaire_versions (status, questionnaire_id);

CREATE TABLE questions (
    id UUID PRIMARY KEY,
    questionnaire_version_id UUID NOT NULL,
    canonical_question_id VARCHAR(64) NOT NULL,
    source_question_number INTEGER NOT NULL,
    source_document VARCHAR(300) NOT NULL,
    original_text TEXT NOT NULL,
    source_language VARCHAR(12) NOT NULL,
    display_order INTEGER NOT NULL,
    primary_domain VARCHAR(100),
    response_format VARCHAR(50),
    clinical_review_status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_questions_questionnaire_version
        FOREIGN KEY (questionnaire_version_id) REFERENCES questionnaire_versions (id) ON DELETE RESTRICT,
    CONSTRAINT uq_questions_source_number
        UNIQUE (questionnaire_version_id, source_question_number),
    CONSTRAINT uq_questions_canonical_id
        UNIQUE (questionnaire_version_id, canonical_question_id),
    CONSTRAINT uq_questions_display_order
        UNIQUE (questionnaire_version_id, display_order),
    CONSTRAINT chk_questions_canonical_id_format
        CHECK (canonical_question_id ~ '^[A-Z][A-Z0-9-]{2,63}$'),
    CONSTRAINT chk_questions_source_number_positive
        CHECK (source_question_number > 0),
    CONSTRAINT chk_questions_source_document_not_blank
        CHECK (btrim(source_document) <> ''),
    CONSTRAINT chk_questions_original_text_not_blank
        CHECK (btrim(original_text) <> ''),
    CONSTRAINT chk_questions_source_language
        CHECK (source_language IN ('en', 'hi', 'hi-Latn')),
    CONSTRAINT chk_questions_display_order_positive
        CHECK (display_order > 0),
    CONSTRAINT chk_questions_primary_domain_not_blank
        CHECK (primary_domain IS NULL OR btrim(primary_domain) <> ''),
    CONSTRAINT chk_questions_response_format_not_blank
        CHECK (response_format IS NULL OR btrim(response_format) <> ''),
    CONSTRAINT chk_questions_review_status
        CHECK (clinical_review_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED'))
);

CREATE INDEX idx_questions_canonical_question_id
    ON questions (canonical_question_id);

CREATE INDEX idx_questions_version_review_order
    ON questions (questionnaire_version_id, clinical_review_status, display_order);

CREATE TABLE question_localizations (
    id UUID PRIMARY KEY,
    question_id UUID NOT NULL,
    language_code VARCHAR(12) NOT NULL,
    localized_text TEXT NOT NULL,
    review_status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_question_localizations_question
        FOREIGN KEY (question_id) REFERENCES questions (id) ON DELETE RESTRICT,
    CONSTRAINT uq_question_localizations_language
        UNIQUE (question_id, language_code),
    CONSTRAINT chk_question_localizations_language
        CHECK (language_code IN ('en', 'hi', 'hi-Latn')),
    CONSTRAINT chk_question_localizations_text_not_blank
        CHECK (btrim(localized_text) <> ''),
    CONSTRAINT chk_question_localizations_review_status
        CHECK (review_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED'))
);

CREATE INDEX idx_question_localizations_language_review
    ON question_localizations (language_code, review_status, question_id);

CREATE OR REPLACE FUNCTION enforce_questionnaire_version_publication()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.status IN ('PUBLISHED', 'ARCHIVED') THEN
            RAISE EXCEPTION 'A questionnaire version must pass through review before publication';
        END IF;
        RETURN NEW;
    END IF;

    IF OLD.status IN ('PUBLISHED', 'ARCHIVED') THEN
        IF NEW.questionnaire_id IS DISTINCT FROM OLD.questionnaire_id
            OR NEW.version_number IS DISTINCT FROM OLD.version_number
            OR NEW.created_at IS DISTINCT FROM OLD.created_at
            OR NEW.published_at IS DISTINCT FROM OLD.published_at
            OR NEW.notes IS DISTINCT FROM OLD.notes THEN
            RAISE EXCEPTION 'Published questionnaire versions are immutable';
        END IF;

        IF OLD.status = 'PUBLISHED' AND NEW.status NOT IN ('PUBLISHED', 'ARCHIVED') THEN
            RAISE EXCEPTION 'A published questionnaire version may only be archived';
        END IF;

        IF OLD.status = 'ARCHIVED' AND NEW.status <> 'ARCHIVED' THEN
            RAISE EXCEPTION 'An archived questionnaire version cannot be reactivated';
        END IF;
    END IF;

    IF NEW.status = 'PUBLISHED' AND OLD.status <> 'PUBLISHED' THEN
        IF NOT EXISTS (
            SELECT 1
            FROM questions q
            WHERE q.questionnaire_version_id = NEW.id
        ) THEN
            RAISE EXCEPTION 'An empty questionnaire version cannot be published';
        END IF;

        IF EXISTS (
            SELECT 1
            FROM questions q
            WHERE q.questionnaire_version_id = NEW.id
              AND q.clinical_review_status <> 'APPROVED'
        ) THEN
            RAISE EXCEPTION 'All questions must be approved before publication';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_enforce_questionnaire_version_publication
BEFORE INSERT OR UPDATE ON questionnaire_versions
FOR EACH ROW
EXECUTE FUNCTION enforce_questionnaire_version_publication();

CREATE OR REPLACE FUNCTION prevent_published_version_delete()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.status IN ('PUBLISHED', 'ARCHIVED') THEN
        RAISE EXCEPTION 'Published or archived questionnaire versions cannot be deleted';
    END IF;
    RETURN OLD;
END;
$$;

CREATE TRIGGER trg_prevent_published_version_delete
BEFORE DELETE ON questionnaire_versions
FOR EACH ROW
EXECUTE FUNCTION prevent_published_version_delete();

CREATE OR REPLACE FUNCTION prevent_published_question_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    old_version_published BOOLEAN := FALSE;
    new_version_published BOOLEAN := FALSE;
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        SELECT status IN ('PUBLISHED', 'ARCHIVED')
          INTO old_version_published
          FROM questionnaire_versions
         WHERE id = OLD.questionnaire_version_id;
    END IF;

    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        SELECT status IN ('PUBLISHED', 'ARCHIVED')
          INTO new_version_published
          FROM questionnaire_versions
         WHERE id = NEW.questionnaire_version_id;
    END IF;

    IF COALESCE(old_version_published, FALSE) OR COALESCE(new_version_published, FALSE) THEN
        RAISE EXCEPTION 'Questions in a published or archived questionnaire version are immutable';
    END IF;

    IF TG_OP IN ('INSERT', 'UPDATE') AND EXISTS (
        SELECT 1
          FROM questions existing_question
          JOIN questionnaire_versions existing_version
            ON existing_version.id = existing_question.questionnaire_version_id
          JOIN questionnaire_versions new_version
            ON new_version.id = NEW.questionnaire_version_id
         WHERE existing_question.canonical_question_id = NEW.canonical_question_id
           AND existing_question.id <> NEW.id
           AND existing_version.questionnaire_id <> new_version.questionnaire_id
    ) THEN
        RAISE EXCEPTION 'A canonical question ID cannot be reused by another questionnaire';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_prevent_published_question_mutation
BEFORE INSERT OR UPDATE OR DELETE ON questions
FOR EACH ROW
EXECUTE FUNCTION prevent_published_question_mutation();

CREATE OR REPLACE FUNCTION prevent_published_localization_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    old_version_published BOOLEAN := FALSE;
    new_version_published BOOLEAN := FALSE;
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        SELECT qv.status IN ('PUBLISHED', 'ARCHIVED')
          INTO old_version_published
          FROM questions q
          JOIN questionnaire_versions qv ON qv.id = q.questionnaire_version_id
         WHERE q.id = OLD.question_id;
    END IF;

    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        SELECT qv.status IN ('PUBLISHED', 'ARCHIVED')
          INTO new_version_published
          FROM questions q
          JOIN questionnaire_versions qv ON qv.id = q.questionnaire_version_id
         WHERE q.id = NEW.question_id;
    END IF;

    IF COALESCE(old_version_published, FALSE) OR COALESCE(new_version_published, FALSE) THEN
        RAISE EXCEPTION 'Localizations in a published or archived questionnaire version are immutable';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_prevent_published_localization_mutation
BEFORE INSERT OR UPDATE OR DELETE ON question_localizations
FOR EACH ROW
EXECUTE FUNCTION prevent_published_localization_mutation();
