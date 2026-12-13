"""
Comprehensive ML Evaluation Metrics and Clinical Research Governance Auditing.
Reports sensitivity, specificity, precision, F1, AUROC, Brier score, and subgroup metrics.
"""

from typing import Any, Dict, List, Optional
import numpy as np
from sklearn.metrics import (
    brier_score_loss,
    confusion_matrix,
    f1_score,
    precision_recall_fscore_support,
    roc_auc_score,
)
from sklearn.preprocessing import label_binarize

from .schemas import ScreeningTarget


def evaluate_classifier(
    y_true: List[str],
    y_pred: List[str],
    y_prob: Optional[np.ndarray] = None,
    classes: Optional[List[str]] = None,
    subgroups: Optional[Dict[str, List[str]]] = None,
) -> Dict[str, Any]:
    """
    Evaluates multi-class classification performance with healthcare research metrics:
    - Sensitivity (recall) & Specificity per class
    - Precision & F1 score
    - Multi-class One-vs-Rest AUROC
    - Brier Calibration score
    - Subgroup performance
    - Small sample warnings (< 30 observations)
    """
    if classes is None:
        classes = [t.value for t in ScreeningTarget]

    y_true_arr = np.array(y_true)
    y_pred_arr = np.array(y_pred)

    total_samples = len(y_true_arr)
    small_sample_warning = total_samples < 30

    # Confusion matrix
    cm = confusion_matrix(y_true_arr, y_pred_arr, labels=classes)

    # Per-class metrics: sensitivity, precision, f1
    precision, recall, f1, support = precision_recall_fscore_support(
        y_true_arr, y_pred_arr, labels=classes, zero_division=0
    )

    # Calculate per-class specificity: TN / (TN + FP)
    per_class_metrics: Dict[str, Dict[str, Any]] = {}
    for idx, cls_name in enumerate(classes):
        tp = int(cm[idx, idx])
        fn = int(np.sum(cm[idx, :]) - tp)
        fp = int(np.sum(cm[:, idx]) - tp)
        tn = int(total_samples - (tp + fn + fp))

        sensitivity = float(tp / (tp + fn)) if (tp + fn) > 0 else 0.0
        specificity = float(tn / (tn + fp)) if (tn + fp) > 0 else 0.0
        class_support = int(support[idx])

        per_class_metrics[cls_name] = {
            "sensitivity_recall": round(sensitivity, 4),
            "specificity": round(specificity, 4),
            "precision": round(float(precision[idx]), 4),
            "f1_score": round(float(f1[idx]), 4),
            "support": class_support,
            "small_sample_flag": class_support < 15,
        }

    # Macro and weighted F1
    macro_f1 = float(f1_score(y_true_arr, y_pred_arr, labels=classes, average="macro", zero_division=0))
    weighted_f1 = float(f1_score(y_true_arr, y_pred_arr, labels=classes, average="weighted", zero_division=0))

    # AUROC & Brier score calculation if probabilities provided
    auroc_ovr = None
    brier_score = None

    if y_prob is not None and y_prob.shape[1] == len(classes):
        try:
            y_bin = label_binarize(y_true_arr, classes=classes)
            if y_bin.shape[1] == 1:
                # Binary fallback
                auroc_ovr = float(roc_auc_score(y_bin, y_prob[:, 1]))
            else:
                auroc_ovr = float(roc_auc_score(y_bin, y_prob, multi_class="ovr", average="macro"))
        except Exception:
            auroc_ovr = None

        # Multi-class Brier score: mean squared error between one-hot true and probability vector
        try:
            y_bin = label_binarize(y_true_arr, classes=classes)
            brier_score = float(np.mean(np.sum((y_prob - y_bin) ** 2, axis=1)))
        except Exception:
            brier_score = None

    # Subgroup metrics (e.g. by age band)
    subgroup_metrics: Dict[str, Any] = {}
    if subgroups:
        for group_name, group_indices in subgroups.items():
            if not group_indices:
                continue
            idx_list = [i for i, g in enumerate(group_indices) if g]
            if len(idx_list) > 0:
                sub_y_true = y_true_arr[idx_list]
                sub_y_pred = y_pred_arr[idx_list]
                sub_f1 = float(f1_score(sub_y_true, sub_y_pred, average="weighted", zero_division=0))
                subgroup_metrics[group_name] = {
                    "count": len(idx_list),
                    "weighted_f1": round(sub_f1, 4),
                    "small_sample_warning": len(idx_list) < 20,
                }

    return {
        "evaluation_provenance": "RESEARCH_DATA_PIPELINE",
        "research_status": "RESEARCH_ONLY_NOT_FOR_CLINICAL_USE",
        "clinical_validation_status": "NOT_VALIDATED",
        "sample_size": total_samples,
        "small_sample_warning": small_sample_warning,
        "classes": classes,
        "confusion_matrix": cm.tolist(),
        "per_class": per_class_metrics,
        "macro_f1": round(macro_f1, 4),
        "weighted_f1": round(weighted_f1, 4),
        "auroc_ovr": round(auroc_ovr, 4) if auroc_ovr is not None else None,
        "brier_score": round(brier_score, 4) if brier_score is not None else None,
        "subgroups": subgroup_metrics,
    }
