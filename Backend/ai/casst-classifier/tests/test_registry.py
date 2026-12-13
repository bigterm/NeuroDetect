"""
Unit tests for Model Registry, Checksum Integrity, and Overwrite Protection.
"""

from pathlib import Path
import pytest
from sklearn.linear_model import LogisticRegression

from casst.features import CASSTFeatureTransformer
from casst.model_registry import ModelIntegrityError, ModelRegistry


@pytest.fixture
def temp_registry(tmp_path):
    return ModelRegistry(registry_dir=str(tmp_path / "artifacts"))


def test_registry_save_and_load(temp_registry):
    model = LogisticRegression()
    transformer = CASSTFeatureTransformer()

    manifest = temp_registry.save_model(
        model_id="test_model",
        model_version="1.0.0",
        algorithm="logistic_regression",
        model_object=model,
        feature_transformer=transformer,
        dataset_fingerprint="sha256_dummy_fingerprint",
        evaluation_summary={"macro_f1": 0.85},
    )

    assert manifest.model_id == "test_model"
    assert len(manifest.artifact_checksum) == 64

    # Load bundle
    bundle = temp_registry.load_model("test_model", "1.0.0")
    assert bundle["model"] is not None
    assert bundle["transformer"] is not None
    assert bundle["manifest"]["model_id"] == "test_model"


def test_registry_detects_tampered_artifact(temp_registry):
    model = LogisticRegression()
    transformer = CASSTFeatureTransformer()

    temp_registry.save_model(
        model_id="tamper_model",
        model_version="1.0.0",
        algorithm="logistic_regression",
        model_object=model,
        feature_transformer=transformer,
        dataset_fingerprint="sha256_dummy",
        evaluation_summary={},
    )

    # Tamper with the artifact file
    artifact_path = Path(temp_registry.registry_dir) / "tamper_model" / "1.0.0" / "model_bundle.joblib"
    with open(artifact_path, "ab") as f:
        f.write(b"CORRUPTED_BYTES")

    with pytest.raises(ModelIntegrityError, match="INTEGRITY FAILURE"):
        temp_registry.load_model("tamper_model", "1.0.0")


def test_registry_overwrite_protection(temp_registry):
    model = LogisticRegression()
    transformer = CASSTFeatureTransformer()

    temp_registry.save_model(
        model_id="protected_model",
        model_version="1.0.0",
        algorithm="logistic_regression",
        model_object=model,
        feature_transformer=transformer,
        dataset_fingerprint="sha256_dummy",
        evaluation_summary={},
    )

    with pytest.raises(FileExistsError, match="already exists"):
        temp_registry.save_model(
            model_id="protected_model",
            model_version="1.0.0",
            algorithm="logistic_regression",
            model_object=model,
            feature_transformer=transformer,
            dataset_fingerprint="sha256_dummy",
            evaluation_summary={},
            overwrite=False,
        )
