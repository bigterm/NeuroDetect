"""
Unit tests for Dataset Generation, Group-Aware Splitting, and Isolation Verification.
"""

import pytest

from casst.dataset import (
    compute_dataset_fingerprint,
    generate_synthetic_research_dataset,
    group_aware_split,
)
from casst.schemas import ScreeningTarget


def test_synthetic_dataset_generation():
    records = generate_synthetic_research_dataset(n_participants=40, seed=123)
    assert len(records) > 40  # Multiple assessments per child

    # Check targets are represented
    found_targets = {r.reference_label for r in records}
    assert ScreeningTarget.ASD in found_targets
    assert ScreeningTarget.ADHD in found_targets
    assert ScreeningTarget.NEITHER in found_targets


def test_group_aware_split_prevents_child_leakage():
    records = generate_synthetic_research_dataset(n_participants=50, seed=42)
    train_records, test_records = group_aware_split(records, test_size=0.3, random_state=42)

    assert len(train_records) > 0
    assert len(test_records) > 0

    train_children = {r.pseudo_child_id for r in train_records}
    test_children = {r.pseudo_child_id for r in test_records}

    # CRITICAL: Overlap must be strictly empty
    overlap = train_children.intersection(test_children)
    assert len(overlap) == 0, f"Child leakage detected: {overlap}"


def test_dataset_fingerprint_is_deterministic():
    records = generate_synthetic_research_dataset(n_participants=20, seed=99)
    fp1 = compute_dataset_fingerprint(records)
    fp2 = compute_dataset_fingerprint(records)
    assert fp1 == fp2
    assert len(fp1) == 64
