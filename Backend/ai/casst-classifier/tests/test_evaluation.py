"""
Unit tests for Healthcare Evaluation Metrics, Specificity, AUROC, and Small-Sample Flags.
"""

import numpy as np
import pytest

from casst.evaluate import evaluate_classifier


def test_evaluate_classifier_metrics():
    y_true = ["ASD", "ASD", "ADHD", "NEITHER", "ASD_ADHD", "UNCERTAIN"]
    y_pred = ["ASD", "NEITHER", "ADHD", "NEITHER", "ASD_ADHD", "UNCERTAIN"]

    eval_res = evaluate_classifier(y_true, y_pred)

    assert eval_res["sample_size"] == 6
    assert eval_res["small_sample_warning"] is True  # <30 samples
    assert eval_res["research_status"] == "RESEARCH_ONLY_NOT_FOR_CLINICAL_USE"
    assert eval_res["clinical_validation_status"] == "NOT_VALIDATED"

    # Per-class metrics
    per_class = eval_res["per_class"]
    assert "ASD" in per_class
    assert per_class["ASD"]["sensitivity_recall"] == 0.5
    assert per_class["ADHD"]["sensitivity_recall"] == 1.0


def test_evaluate_classifier_with_probabilities():
    classes = ["ASD", "ADHD", "NEITHER"]
    y_true = ["ASD", "ADHD", "NEITHER", "ASD"]
    y_pred = ["ASD", "ADHD", "NEITHER", "ASD"]
    y_prob = np.array([
        [0.8, 0.1, 0.1],
        [0.1, 0.8, 0.1],
        [0.1, 0.1, 0.8],
        [0.7, 0.2, 0.1],
    ])

    eval_res = evaluate_classifier(y_true, y_pred, y_prob=y_prob, classes=classes)

    assert eval_res["auroc_ovr"] is not None
    assert eval_res["auroc_ovr"] >= 0.9
    assert eval_res["brier_score"] is not None
