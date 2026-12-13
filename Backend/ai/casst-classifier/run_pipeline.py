#!/usr/bin/env python3
"""
CLI Runner for the CASST Research Pipeline.
Executes dataset generation, group-aware partitioning, model training, evaluation, and registry export.
"""

import argparse
import json
import sys
from pathlib import Path

# Add src to python path
sys.path.insert(0, str(Path(__file__).parent / "src"))

from casst.dataset import generate_synthetic_research_dataset
from casst.train import CASSTTrainer


def main():
    parser = argparse.ArgumentParser(description="NeuroDetect CASST ML Research Pipeline")
    parser.add_argument("--algorithm", choices=["random_forest", "logistic_regression", "gradient_boosting"], default="random_forest")
    parser.add_argument("--model-id", default="casst_screener_baseline")
    parser.add_argument("--model-version", default="1.0.0")
    parser.add_argument("--n-participants", type=int, default=150)
    parser.add_argument("--artifacts-dir", default="artifacts")
    parser.add_argument("--seed", type=int, default=42)

    args = parser.parse_args()

    print(f"============================================================")
    print(f"NEURODETECT CASST RESEARCH PIPELINE — MODEL TRAINING")
    print(f"Algorithm: {args.algorithm} | Model ID: {args.model_id}:{args.model_version}")
    print(f"Governance: RESEARCH ONLY — NOT FOR CLINICAL USE")
    print(f"============================================================")

    # 1. Generate synthetic research dataset
    print(f"\n[1/4] Generating synthetic pre-clinical research dataset (N={args.n_participants})...")
    records = generate_synthetic_research_dataset(n_participants=args.n_participants, seed=args.seed)
    print(f"Generated {len(records)} assessment records across {args.n_participants} synthetic participants.")

    # 2. Train and evaluate
    print(f"\n[2/4] Executing group-aware training & evaluation...")
    trainer = CASSTTrainer(registry_dir=args.artifacts_dir, random_state=args.seed)
    results = trainer.train_and_evaluate(
        records=records,
        algorithm=args.algorithm,
        model_id=args.model_id,
        model_version=args.model_version,
    )

    print(f"Training completed on {results['train_samples']} samples, evaluated on {results['test_samples']} test samples.")
    print(f"Dataset SHA-256 Fingerprint: {results['dataset_fingerprint'][:16]}...")

    # 3. Print Evaluation Metrics
    eval_res = results["evaluation"]
    print(f"\n[3/4] Evaluation Summary:")
    print(f"  Macro F1:    {eval_res['macro_f1']}")
    print(f"  Weighted F1: {eval_res['weighted_f1']}")
    if eval_res.get("auroc_ovr") is not None:
        print(f"  AUROC (OvR): {eval_res['auroc_ovr']}")
    if eval_res.get("brier_score") is not None:
        print(f"  Brier Score: {eval_res['brier_score']}")

    print("\nPer-Class Sensitivity & Specificity:")
    for cls_name, metrics in eval_res["per_class"].items():
        print(f"  - {cls_name:10s} | Sensitivity: {metrics['sensitivity_recall']:.3f} | Specificity: {metrics['specificity']:.3f} | F1: {metrics['f1_score']:.3f} (N={metrics['support']})")

    # 4. Manifest
    manifest = results["manifest"]
    print(f"\n[4/4] Model Artifact Registered:")
    print(f"  Artifact Checksum: {manifest.artifact_checksum}")
    print(f"  Research Status:   {manifest.research_status}")
    print(f"  Clinical Status:   {manifest.clinical_approval_status}")
    print(f"============================================================")


if __name__ == "__main__":
    main()
