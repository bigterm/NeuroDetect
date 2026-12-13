"""
Unit tests for Controlled Inference Gateway and Clinical Safety Guardrails.
"""

import pytest

from casst.dataset import generate_synthetic_research_dataset
from casst.inference_gateway import (
    ClinicalSafetyError,
    ControlledInferenceGateway,
    UnauthorizedResearchAccessError,
)
from casst.train import CASSTTrainer


@pytest.fixture
def setup_gateway(tmp_path):
    artifacts_dir = str(tmp_path / "artifacts")
    trainer = CASSTTrainer(registry_dir=artifacts_dir, random_state=42)
    records = generate_synthetic_research_dataset(n_participants=30, seed=42)

    trainer.train_and_evaluate(
        records=records,
        algorithm="random_forest",
        model_id="casst_rf_prod_test",
        model_version="1.0.0",
    )

    gateway = ControlledInferenceGateway(registry=trainer.registry)
    test_record = records[0]
    return gateway, test_record


def test_research_inference_succeeds_for_authorized_researcher(setup_gateway):
    gateway, record = setup_gateway

    result = gateway.run_research_screening(
        record=record,
        model_id="casst_rf_prod_test",
        model_version="1.0.0",
        caller_role="RESEARCHER",
        caller_id="researcher-sub-001",
        purpose="RESEARCH_STUDY_EVALUATION",
    )

    assert result.predicted_category in ("ASD", "ADHD", "ASD_ADHD", "NEITHER", "UNCERTAIN")
    assert result.clinical_use_prohibited is True
    assert "RESEARCH OUTPUT ONLY" in result.governance_disclaimer
    assert len(gateway.audit_events) == 1
    assert gateway.audit_events[0].outcome == "SUCCESS_RESEARCH_EVALUATION"


def test_parent_access_is_strictly_denied(setup_gateway):
    gateway, record = setup_gateway

    with pytest.raises(UnauthorizedResearchAccessError, match="Autonomous ML inference cannot be invoked by parent accounts"):
        gateway.run_research_screening(
            record=record,
            model_id="casst_rf_prod_test",
            model_version="1.0.0",
            caller_role="PARENT",
            caller_id="parent-sub-002",
            purpose="HOME_SCREENING",
        )

    assert gateway.audit_events[-1].outcome == "DENIED_PARENT_ACCESS_PROHIBITED"


def test_clinical_diagnosis_purpose_is_strictly_prohibited(setup_gateway):
    gateway, record = setup_gateway

    with pytest.raises(ClinicalSafetyError, match="Clinical safety violation"):
        gateway.run_research_screening(
            record=record,
            model_id="casst_rf_prod_test",
            model_version="1.0.0",
            caller_role="DOCTOR",
            caller_id="doctor-sub-003",
            purpose="CLINICAL_DIAGNOSIS",
        )

    assert gateway.audit_events[-1].outcome == "BLOCKED_CLINICAL_DIAGNOSIS_PROHIBITED"
