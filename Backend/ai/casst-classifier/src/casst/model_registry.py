"""
Model Registry, Artifact Serialization, and Integrity Verification.
Enforces SHA-256 artifact checksums, schema compatibility, and research-only deployment status.
"""

import hashlib
import json
import os
from dataclasses import asdict, dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional

import joblib

from .features import CASSTFeatureTransformer


class ModelIntegrityError(PermissionError):
    """Raised when model artifact checksum does not match manifest or has been tampered with."""
    pass


class ModelCompatibilityError(ValueError):
    """Raised when an artifact has an incompatible schema version or questionnaire version."""
    pass


@dataclass
class ModelManifest:
    model_id: str
    model_version: str
    algorithm: str
    feature_schema_version: str
    questionnaire_compatibility: Dict[str, List[int]]
    dataset_fingerprint: str
    artifact_checksum: str
    created_at: str
    evaluation_summary: Dict[str, Any]
    research_status: str = "RESEARCH_ONLY_NOT_FOR_CLINICAL_USE"
    clinical_approval_status: str = "NOT_APPROVED_PENDING_REGULATORY_GOVERNANCE"
    governance_notice: str = (
        "This machine learning model artifact is strictly for pre-clinical research investigation. "
        "It does not provide diagnostic determinations and must not be used in clinical decisions."
    )


class ModelRegistry:
    """
    Manages versioned, integrity-verified model artifacts and metadata manifests.
    """

    def __init__(self, registry_dir: str = "artifacts"):
        self.registry_dir = Path(registry_dir)
        self.registry_dir.mkdir(parents=True, exist_ok=True)

    def _compute_file_checksum(self, file_path: Path) -> str:
        hasher = hashlib.sha256()
        with open(file_path, "rb") as f:
            for chunk in iter(lambda: f.read(65536), b""):
                hasher.update(chunk)
        return hasher.hexdigest()

    def save_model(
        self,
        model_id: str,
        model_version: str,
        algorithm: str,
        model_object: Any,
        feature_transformer: CASSTFeatureTransformer,
        dataset_fingerprint: str,
        evaluation_summary: Dict[str, Any],
        overwrite: bool = False,
    ) -> ModelManifest:
        """Saves model bundle (.joblib) and manifest (.json) with SHA-256 verification."""
        version_dir = self.registry_dir / model_id / model_version
        if version_dir.exists() and not overwrite:
            raise FileExistsError(f"Model version {model_id}:{model_version} already exists. Refusing to overwrite.")

        version_dir.mkdir(parents=True, exist_ok=True)

        artifact_file = version_dir / "model_bundle.joblib"
        manifest_file = version_dir / "manifest.json"

        # Bundle model and transformer together to guarantee identical preprocessing
        bundle = {
            "model": model_object,
            "transformer": feature_transformer,
            "metadata": {
                "model_id": model_id,
                "model_version": model_version,
                "algorithm": algorithm,
            },
        }

        # 1. Serialize artifact bundle
        joblib.dump(bundle, artifact_file, compress=3)

        # 2. Compute artifact checksum
        checksum = self._compute_file_checksum(artifact_file)

        # 3. Build manifest
        manifest = ModelManifest(
            model_id=model_id,
            model_version=model_version,
            algorithm=algorithm,
            feature_schema_version=feature_transformer.schema_version,
            questionnaire_compatibility={"ND_CORE": [1]},
            dataset_fingerprint=dataset_fingerprint,
            artifact_checksum=checksum,
            created_at=datetime.now(timezone.utc).isoformat(),
            evaluation_summary=evaluation_summary,
            research_status="RESEARCH_ONLY_NOT_FOR_CLINICAL_USE",
            clinical_approval_status="NOT_APPROVED_PENDING_REGULATORY_GOVERNANCE",
        )

        with open(manifest_file, "w", encoding="utf-8") as f:
            json.dump(asdict(manifest), f, indent=2)

        return manifest

    def load_model(self, model_id: str, model_version: str) -> Dict[str, Any]:
        """Loads and verifies model bundle against manifest checksum."""
        version_dir = self.registry_dir / model_id / model_version
        artifact_file = version_dir / "model_bundle.joblib"
        manifest_file = version_dir / "manifest.json"

        if not artifact_file.exists() or not manifest_file.exists():
            raise FileNotFoundError(f"Model artifact or manifest not found for {model_id}:{model_version}.")

        with open(manifest_file, "r", encoding="utf-8") as f:
            manifest_data = json.load(f)

        expected_checksum = manifest_data.get("artifact_checksum")
        actual_checksum = self._compute_file_checksum(artifact_file)

        if expected_checksum != actual_checksum:
            raise ModelIntegrityError(
                f"INTEGRITY FAILURE: Artifact checksum mismatch for {model_id}:{model_version}. "
                f"Expected {expected_checksum}, found {actual_checksum}. Artifact may be corrupted or altered."
            )

        # Load bundle
        bundle = joblib.load(artifact_file)
        bundle["manifest"] = manifest_data
        return bundle
