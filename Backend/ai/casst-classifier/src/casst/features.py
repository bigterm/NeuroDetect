"""
Deterministic Feature Engineering & Preprocessing Pipeline for CASST.
Explicitly encodes response status and missing semantics without data leakage.
"""

from typing import Any, Dict, List, Optional
import numpy as np
import pandas as pd
from sklearn.base import BaseEstimator, TransformerMixin

from .schemas import (
    CANONICAL_PRESENTING_CONCERNS,
    CANONICAL_QUESTION_IDS,
    FEATURE_SCHEMA_VERSION,
    SUPPORTED_QUESTIONNAIRE_CODE,
    SUPPORTED_QUESTIONNAIRE_VERSION,
    ResearchAssessmentRecord,
    ResponseStatus,
)


class UnsupportedQuestionnaireSchemaError(ValueError):
    """Raised when an incompatible questionnaire code or version is passed."""
    pass


class CASSTFeatureTransformer(BaseEstimator, TransformerMixin):
    """
    Deterministic feature transformer:
    - Encodes questionnaire items with separate value and explicit missingness indicators.
    - Encodes age band and presenting concerns.
    - Preserves exact feature column ordering across training and inference.
    """

    def __init__(self):
        self.schema_version = FEATURE_SCHEMA_VERSION
        self.question_ids = list(CANONICAL_QUESTION_IDS)
        self.concerns = list(CANONICAL_PRESENTING_CONCERNS)
        self.feature_names_: List[str] = self._build_feature_names()
        self.mean_age_: float = 36.0
        self.std_age_: float = 12.0
        self.is_fitted_: bool = False

    def _build_feature_names(self) -> List[str]:
        names = []
        for qid in self.question_ids:
            names.extend([
                f"{qid}__val",
                f"{qid}__is_answered",
                f"{qid}__is_skipped",
                f"{qid}__is_not_asked",
                f"{qid}__is_unresolved",
            ])
        # Age features
        names.extend([
            "age_months_norm",
            "age__is_missing",
            "age_band__18_24",
            "age_band__25_36",
            "age_band__37_48",
            "age_band__49_60",
            "age_band__61_plus",
        ])
        # Presenting concerns
        for c in self.concerns:
            names.append(f"concern__{c}")
        return names

    def fit(self, records: List[ResearchAssessmentRecord], y=None):
        """Fit preprocessing statistics strictly on training data."""
        ages = [r.age_months for r in records if r.age_months is not None]
        if ages:
            self.mean_age_ = float(np.mean(ages))
            std = float(np.std(ages))
            self.std_age_ = std if std > 0.0 else 12.0
        self.is_fitted_ = True
        return self

    def transform(self, records: List[ResearchAssessmentRecord]) -> np.ndarray:
        """Transforms structured research records into deterministic feature matrix."""
        rows = []
        for r in records:
            # Validate schema version
            if r.questionnaire_code != SUPPORTED_QUESTIONNAIRE_CODE or r.questionnaire_version != SUPPORTED_QUESTIONNAIRE_VERSION:
                raise UnsupportedQuestionnaireSchemaError(
                    f"Unsupported instrument: {r.questionnaire_code}:v{r.questionnaire_version}. "
                    f"Expected {SUPPORTED_QUESTIONNAIRE_CODE}:v{SUPPORTED_QUESTIONNAIRE_VERSION}."
                )

            row: Dict[str, float] = {}

            # Question features
            for qid in self.question_ids:
                resp = r.responses.get(qid)
                if resp is None or resp.answer_status == ResponseStatus.NOT_ASKED:
                    row[f"{qid}__val"] = 0.0
                    row[f"{qid}__is_answered"] = 0.0
                    row[f"{qid}__is_skipped"] = 0.0
                    row[f"{qid}__is_not_asked"] = 1.0
                    row[f"{qid}__is_unresolved"] = 0.0
                elif resp.answer_status == ResponseStatus.SKIPPED:
                    row[f"{qid}__val"] = 0.0
                    row[f"{qid}__is_answered"] = 0.0
                    row[f"{qid}__is_skipped"] = 1.0
                    row[f"{qid}__is_not_asked"] = 0.0
                    row[f"{qid}__is_unresolved"] = 0.0
                elif resp.answer_status in (ResponseStatus.UNRESOLVED, ResponseStatus.NOT_APPLICABLE):
                    row[f"{qid}__val"] = 0.0
                    row[f"{qid}__is_answered"] = 0.0
                    row[f"{qid}__is_skipped"] = 0.0
                    row[f"{qid}__is_not_asked"] = 0.0
                    row[f"{qid}__is_unresolved"] = 1.0
                else:  # ANSWERED
                    ans = resp.normalized_answer
                    val = 1.0 if ans == "YES" else (0.5 if ans == "SOMETIMES" else 0.0)
                    row[f"{qid}__val"] = val
                    row[f"{qid}__is_answered"] = 1.0
                    row[f"{qid}__is_skipped"] = 0.0
                    row[f"{qid}__is_not_asked"] = 0.0
                    row[f"{qid}__is_unresolved"] = 0.0

            # Age features
            if r.age_months is None:
                row["age_months_norm"] = 0.0
                row["age__is_missing"] = 1.0
                row["age_band__18_24"] = 0.0
                row["age_band__25_36"] = 0.0
                row["age_band__37_48"] = 0.0
                row["age_band__49_60"] = 0.0
                row["age_band__61_plus"] = 0.0
            else:
                row["age_months_norm"] = float((r.age_months - self.mean_age_) / self.std_age_)
                row["age__is_missing"] = 0.0
                row["age_band__18_24"] = 1.0 if 18 <= r.age_months <= 24 else 0.0
                row["age_band__25_36"] = 1.0 if 25 <= r.age_months <= 36 else 0.0
                row["age_band__37_48"] = 1.0 if 37 <= r.age_months <= 48 else 0.0
                row["age_band__49_60"] = 1.0 if 49 <= r.age_months <= 60 else 0.0
                row["age_band__61_plus"] = 1.0 if r.age_months > 60 else 0.0

            # Presenting concerns features
            concerns_set = set(r.presenting_concerns or [])
            for c in self.concerns:
                row[f"concern__{c}"] = 1.0 if c in concerns_set else 0.0

            rows.append([row[name] for name in self.feature_names_])

        return np.array(rows, dtype=np.float32)

    def to_dict(self) -> Dict[str, Any]:
        """Serialize configuration for audit and version tracking."""
        return {
            "schema_version": self.schema_version,
            "mean_age": self.mean_age_,
            "std_age": self.std_age_,
            "feature_names": self.feature_names_,
            "num_features": len(self.feature_names_),
        }

    @classmethod
    def from_dict(cls, data: Dict[str, Any]) -> "CASSTFeatureTransformer":
        transformer = cls()
        transformer.mean_age_ = data.get("mean_age", 36.0)
        transformer.std_age_ = data.get("std_age", 12.0)
        transformer.is_fitted_ = True
        return transformer
