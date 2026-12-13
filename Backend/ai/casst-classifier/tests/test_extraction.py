"""
Unit tests for Research Data Extraction, Consent Verification, and Pseudonymization.
"""

import pytest

from casst.research_extractor import ResearchConsentError, ResearchExtractor
from casst.schemas import (
    RESEARCH_CONSENT_CODE,
    ResponseStatus,
    ScreeningTarget,
)


@pytest.fixture
def extractor():
    return ResearchExtractor(salt="test_salt_12345")


@pytest.fixture
def sample_snapshot():
    return {
        "assessment": {
            "assessmentId": "11111111-2222-3333-4444-555555555555",
            "participantReference": "child-uuid-9999",
            "status": "SUBMITTED",
            "ageMonths": 36,
            "district": "Bengaluru Urban",
            "firstConcernAgeMonths": 24,
            "presentingConcerns": ["SPEECH_DELAY", "LIMITED_EYE_CONTACT"],
            "questionnaireVersions": {"ND_CORE": 1},
        },
        "responses": [
            {
                "question": {"questionId": "SOC_01", "questionnaireCode": "ND_CORE", "questionnaireVersion": 1},
                "answerStatus": "ANSWERED",
                "normalizedAnswer": "YES",
            },
            {
                "question": {"questionId": "SOC_02", "questionnaireCode": "ND_CORE", "questionnaireVersion": 1},
                "answerStatus": "SKIPPED",
                "normalizedAnswer": None,
            },
        ],
    }


def test_extraction_succeeds_with_valid_research_consent(extractor, sample_snapshot):
    consent = {
        "consent_code": RESEARCH_CONSENT_CODE,
        "is_active": True,
        "is_withdrawn": False,
    }
    record = extractor.parse_assessment_snapshot(sample_snapshot, consent)

    assert record.pseudo_assessment_id.startswith("asm_")
    assert record.pseudo_child_id.startswith("child_")
    assert "child-uuid-9999" not in record.pseudo_child_id
    assert record.age_months == 36
    assert "SPEECH_DELAY" in record.presenting_concerns
    assert record.responses["SOC_01"].answer_status == ResponseStatus.ANSWERED
    assert record.responses["SOC_01"].normalized_answer == "YES"
    assert record.responses["SOC_02"].answer_status == ResponseStatus.SKIPPED


def test_extraction_fails_without_research_specific_consent(extractor, sample_snapshot):
    clinical_only_consent = {
        "consent_code": "CAREGIVER_DATA_COLLECTION_DEV_V1",
        "is_active": True,
        "is_withdrawn": False,
    }
    with pytest.raises(ResearchConsentError, match="Missing or invalid research-specific consent"):
        extractor.parse_assessment_snapshot(sample_snapshot, clinical_only_consent)


def test_extraction_fails_when_consent_withdrawn(extractor, sample_snapshot):
    withdrawn_consent = {
        "consent_code": RESEARCH_CONSENT_CODE,
        "is_active": True,
        "is_withdrawn": True,
    }
    with pytest.raises(ResearchConsentError, match="Consent has been withdrawn"):
        extractor.parse_assessment_snapshot(sample_snapshot, withdrawn_consent)


def test_pseudonymization_is_deterministic_and_salted(extractor):
    id1 = extractor.pseudonymize_identifier("child", "child-1234")
    id2 = extractor.pseudonymize_identifier("child", "child-1234")
    assert id1 == id2

    diff_salt = ResearchExtractor(salt="different_salt")
    id3 = diff_salt.pseudonymize_identifier("child", "child-1234")
    assert id1 != id3
