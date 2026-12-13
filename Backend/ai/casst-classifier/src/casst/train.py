"""
Reproducible Training Pipeline for CASST Baseline Classifiers.
Supports Logistic Regression, Random Forest, and Gradient Boosting with group-aware partitioning.
"""

from typing import Any, Dict, List, Optional, Tuple
import numpy as np
from sklearn.ensemble import HistGradientBoostingClassifier, RandomForestClassifier
from sklearn.linear_model import LogisticRegression

from .dataset import compute_dataset_fingerprint, group_aware_split
from .evaluate import evaluate_classifier
from .features import CASSTFeatureTransformer
from .model_registry import ModelRegistry
from .schemas import ResearchAssessmentRecord, ScreeningTarget


class CASSTTrainer:
    """
    Orchestrates group-aware training, hyperparameter configuration, and model serialization.
    """

    def __init__(self, registry_dir: str = "artifacts", random_state: int = 42):
        self.registry = ModelRegistry(registry_dir=registry_dir)
        self.random_state = random_state

    def _build_model(self, algorithm: str) -> Any:
        algo = algorithm.lower().strip()
        if algo == "random_forest":
            return RandomForestClassifier(
                n_estimators=100,
                max_depth=6,
                min_samples_split=4,
                class_weight="balanced_subsample",
                random_state=self.random_state,
                n_jobs=-1,
            )
        elif algo == "logistic_regression":
            return LogisticRegression(
                max_iter=1000,
                class_weight="balanced",
                random_state=self.random_state,
                solver="lbfgs",
            )
        elif algo == "gradient_boosting":
            return HistGradientBoostingClassifier(
                max_iter=100,
                max_depth=4,
                learning_rate=0.05,
                random_state=self.random_state,
            )
        else:
            raise ValueError(f"Unknown algorithm: {algorithm}. Supported: random_forest, logistic_regression, gradient_boosting.")

    def train_and_evaluate(
        self,
        records: List[ResearchAssessmentRecord],
        algorithm: str = "random_forest",
        model_id: str = "casst_screener_v1",
        model_version: str = "1.0.0",
        test_size: float = 0.25,
        save_artifact: bool = True,
    ) -> Dict[str, Any]:
        """
        Executes end-to-end training and evaluation:
        1. Validates records have reference labels.
        2. Computes dataset fingerprint.
        3. Partitions data by child ID (GroupShuffleSplit).
        4. Fits transformer on train partition only.
        5. Trains baseline classifier.
        6. Evaluates on test partition with healthcare metrics.
        7. Saves artifact bundle with SHA-256 checksum in registry.
        """
        labeled_records = [r for r in records if r.reference_label is not None]
        if len(labeled_records) < 10:
            raise ValueError(f"Insufficient labeled records for training. Found {len(labeled_records)}, required at least 10.")

        dataset_fingerprint = compute_dataset_fingerprint(labeled_records)

        # 1. Group-aware train/test separation
        train_records, test_records = group_aware_split(
            labeled_records, test_size=test_size, random_state=self.random_state
        )

        # 2. Fit preprocessing transformer on TRAIN partition only
        transformer = CASSTFeatureTransformer()
        transformer.fit(train_records)

        X_train = transformer.transform(train_records)
        y_train = [r.reference_label.value for r in train_records]

        X_test = transformer.transform(test_records)
        y_test = [r.reference_label.value for r in test_records]

        # 3. Train model
        model = self._build_model(algorithm)
        model.fit(X_train, y_train)

        # 4. Predict on test partition
        y_pred = model.predict(X_test)
        classes = list(model.classes_)

        y_prob = None
        if hasattr(model, "predict_proba"):
            y_prob = model.predict_proba(X_test)

        # Build subgroups for evaluation (e.g. by age band)
        subgroups = {
            "age_18_36": [r.age_months is not None and r.age_months <= 36 for r in test_records],
            "age_37_60": [r.age_months is not None and 36 < r.age_months <= 60 for r in test_records],
        }

        # 5. Compute clinical research evaluation metrics
        eval_results = evaluate_classifier(
            y_true=y_test,
            y_pred=list(y_pred),
            y_prob=y_prob,
            classes=classes,
            subgroups=subgroups,
        )

        manifest = None
        if save_artifact:
            manifest = self.registry.save_model(
                model_id=model_id,
                model_version=model_version,
                algorithm=algorithm,
                model_object=model,
                feature_transformer=transformer,
                dataset_fingerprint=dataset_fingerprint,
                evaluation_summary=eval_results,
                overwrite=True,
            )

        return {
            "model_id": model_id,
            "model_version": model_version,
            "algorithm": algorithm,
            "train_samples": len(train_records),
            "test_samples": len(test_records),
            "dataset_fingerprint": dataset_fingerprint,
            "evaluation": eval_results,
            "manifest": manifest,
        }
