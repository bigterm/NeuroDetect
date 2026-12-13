"""
Unit tests for Feature Transformation, Missing Semantics, and Schema Compatibility.
"""

import numpy as np
import pytest

from casst.features import CASSTFeatureTransformer, UnsupportedQuestionnaireSchemaError
from casst.schemas import (
    CANONICAL_QUESTION_IDS,
    QuestionResponse,
    ResearchAssessmentRecord,
    ResponseStatus,
    ScreeningTarget,
)


@pytest.fixture
def sample_record():
    responses = {
        "SOC_01": QuestionResponse(
            question_id="SOC_01",
            questionnaire_code="ND_CORE",
            questionnaire_version=1,
            answer_status=ResponseStatus.ANSWERED,
            normalized_answer="YES",
        ),
        "SOC_02": QuestionResponse(
            question_id="SOC_02",
            questionnaire_code="ND_CORE",
            questionnaire_version=1,
            answer_status=ResponseStatus.SKIPPED,
            normalized_answer=None,
        ),
        "COMM_01": QuestionResponse(
            question_id="COMM_01",
            questionnaire_code="ND_CORE",
            questionnaire_version=1,
            answer_status=ResponseStatus.NOT_ASKED,
            normalized_answer=None,
        ),
        "REP_01": QuestionResponse(
            question_id="REP_01",
            questionnaire_code="ND_CORE",
            questionnaire_version=1,
            answer_status=ResponseStatus.ANSWERED,
            normalized_answer="NO",
        ),
    }

    return ResearchAssessmentRecord(
        pseudo_assessment_id="asm_test_01",
        pseudo_child_id="child_test_01",
        questionnaire_code="ND_CORE",
        questionnaire_version=1,
        age_months=30,
        presenting_concerns=["SPEECH_DELAY"],
        responses=responses,
        reference_label=ScreeningTarget.ASD,
    )


def test_feature_transformer_dimensions_and_semantics(sample_record):
    transformer = CASSTFeatureTransformer()
    transformer.fit([sample_record])

    X = transformer.transform([sample_record])
    feature_names = transformer.feature_names_

    assert X.shape[0] == 1
    assert X.shape[1] == len(feature_names)

    # 1. SOC_01 was YES: val=1.0, is_answered=1.0, is_skipped=0.0
    soc1_val_idx = feature_names.index("SOC_01__val")
    soc1_ans_idx = feature_names.index("SOC_01__is_answered")
    soc1_skip_idx = feature_names.index("SOC_01__is_skipped")
    assert X[0, soc1_val_idx] == 1.0
    assert X[0, soc1_ans_idx] == 1.0
    assert X[0, soc1_skip_idx] == 0.0

    # 2. SOC_02 was SKIPPED: val=0.0, is_answered=0.0, is_skipped=1.0
    soc2_val_idx = feature_names.index("SOC_02__val")
    soc2_ans_idx = feature_names.index("SOC_02__is_answered")
    soc2_skip_idx = feature_names.index("SOC_02__is_skipped")
    assert X[0, soc2_val_idx] == 0.0
    assert X[0, soc2_ans_idx] == 0.0
    assert X[0, soc2_skip_idx] == 1.0  # Explicitly flagged as skipped!

    # 3. COMM_01 was NOT_ASKED: is_not_asked=1.0
    comm1_not_asked_idx = feature_names.index("COMM_01__is_not_asked")
    assert X[0, comm1_not_asked_idx] == 1.0

    # 4. REP_01 was NO: val=0.0, is_answered=1.0
    rep1_val_idx = feature_names.index("REP_01__val")
    rep1_ans_idx = feature_names.index("REP_01__is_answered")
    assert X[0, rep1_val_idx] == 0.0
    assert X[0, rep1_ans_idx] == 1.0

    # 5. Age 30 falls in 25-36 months band
    age_band_idx = feature_names.index("age_band__25_36")
    assert X[0, age_band_idx] == 1.0


def test_unsupported_schema_version_is_rejected(sample_record):
    bad_record = ResearchAssessmentRecord(
        pseudo_assessment_id="asm_bad",
        pseudo_child_id="child_bad",
        questionnaire_code="UNKNOWN_INSTRUMENT",
        questionnaire_version=99,
        age_months=24,
        presenting_concerns=[],
        responses={},
    )
    transformer = CASSTFeatureTransformer()
    with pytest.raises(UnsupportedQuestionnaireSchemaError, match="Unsupported instrument"):
        transformer.transform([bad_record])


def test_transformer_serialization():
    transformer = CASSTFeatureTransformer()
    transformer.mean_age_ = 32.5
    transformer.std_age_ = 10.2
    transformer.is_fitted_ = True

    config = transformer.to_dict()
    restored = CASSTFeatureTransformer.from_dict(config)

    assert restored.mean_age_ == 32.5
    assert restored.std_age_ == 10.2
    assert restored.is_fitted_ is True
