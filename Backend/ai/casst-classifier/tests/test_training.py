"""
Unit tests for End-to-End Training and Candidate Baselines.
"""

import pytest

from casst.dataset import generate_synthetic_research_dataset
from casst.train import CASSTTrainer


@pytest.fixture
def trainer(tmp_path):
    return CASSTTrainer(registry_dir=str(tmp_path / "artifacts"), random_state=42)


@pytest.fixture
def dataset():
    return generate_synthetic_research_dataset(n_participants=40, seed=42)


def test_train_random_forest(trainer, dataset):
    result = trainer.train_and_evaluate(
        records=dataset,
        algorithm="random_forest",
        model_id="casst_rf_test",
        model_version="1.0.0",
        test_size=0.25,
    )

    assert result["model_id"] == "casst_rf_test"
    assert result["algorithm"] == "random_forest"
    assert result["train_samples"] > 0
    assert result["test_samples"] > 0
    assert "evaluation" in result
    assert result["evaluation"]["macro_f1"] >= 0.0
    assert result["manifest"] is not None


def test_train_logistic_regression(trainer, dataset):
    result = trainer.train_and_evaluate(
        records=dataset,
        algorithm="logistic_regression",
        model_id="casst_lr_test",
        model_version="1.0.0",
        test_size=0.25,
    )

    assert result["algorithm"] == "logistic_regression"
    assert result["evaluation"]["macro_f1"] >= 0.0


def test_train_gradient_boosting(trainer, dataset):
    result = trainer.train_and_evaluate(
        records=dataset,
        algorithm="gradient_boosting",
        model_id="casst_gb_test",
        model_version="1.0.0",
        test_size=0.25,
    )

    assert result["algorithm"] == "gradient_boosting"
    assert result["evaluation"]["macro_f1"] >= 0.0
