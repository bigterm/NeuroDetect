"""
Dataset Loader, Group-Aware Partitioning, and Synthetic Test Fixtures Generator.
Enforces that multiple assessments from the same child never cross train/test splits.
"""

import hashlib
import json
import random
from typing import Dict, List, Optional, Set, Tuple

import numpy as np
from sklearn.model_selection import GroupShuffleSplit

from .schemas import (
    CANONICAL_PRESENTING_CONCERNS,
    CANONICAL_QUESTION_IDS,
    RESEARCH_CONSENT_CODE,
    SUPPORTED_QUESTIONNAIRE_CODE,
    SUPPORTED_QUESTIONNAIRE_VERSION,
    QuestionResponse,
    ResearchAssessmentRecord,
    ResponseStatus,
    ScreeningTarget,
)


def compute_dataset_fingerprint(records: List[ResearchAssessmentRecord]) -> str:
    """Computes a deterministic SHA-256 fingerprint for a collection of research records."""
    hasher = hashlib.sha256()
    # Sort by pseudo_assessment_id to ensure order invariance
    sorted_ids = sorted([r.pseudo_assessment_id for r in records])
    for aid in sorted_ids:
        hasher.update(aid.encode("utf-8"))
    return hasher.hexdigest()


def generate_synthetic_research_dataset(
    n_participants: int = 150,
    seed: int = 42,
) -> List[ResearchAssessmentRecord]:
    """
    Generates realistic synthetic pre-clinical research records with non-clinical labels.
    Includes multiple assessments per child to evaluate group-aware splitting.
    """
    rng = random.Random(seed)
    np_rng = np.random.RandomState(seed)

    records: List[ResearchAssessmentRecord] = []
    targets = [
        ScreeningTarget.ASD,
        ScreeningTarget.ADHD,
        ScreeningTarget.ASD_ADHD,
        ScreeningTarget.NEITHER,
        ScreeningTarget.UNCERTAIN,
    ]
    target_weights = [0.25, 0.25, 0.15, 0.25, 0.10]

    for i in range(n_participants):
        child_id = f"child_syn_{i:04d}"
        target = rng.choices(targets, weights=target_weights, k=1)[0]
        age = int(np_rng.choice([20, 24, 30, 36, 42, 48, 54, 60]))

        # Select presenting concerns based on synthetic target profile
        if target == ScreeningTarget.ASD:
            concerns = ["SPEECH_DELAY", "LIMITED_EYE_CONTACT"]
        elif target == ScreeningTarget.ADHD:
            concerns = ["HYPERACTIVITY", "BEHAVIORAL_CHALLENGES"]
        elif target == ScreeningTarget.ASD_ADHD:
            concerns = ["SPEECH_DELAY", "HYPERACTIVITY", "SOCIAL_INTERACTION"]
        elif target == ScreeningTarget.NEITHER:
            concerns = ["SOCIAL_INTERACTION"]
        else:
            concerns = ["BEHAVIORAL_CHALLENGES"]

        # Number of longitudinal/repeated assessments for this child (1 to 3)
        num_assessments = rng.choice([1, 2, 2, 3])

        for a_idx in range(num_assessments):
            assessment_id = f"asm_syn_{i:04d}_{a_idx}"
            responses: Dict[str, QuestionResponse] = {}

            for qid in CANONICAL_QUESTION_IDS:
                # Decide status (mostly ANSWERED, occasionally SKIPPED or NOT_ASKED)
                p_skip = 0.05
                p_unresolved = 0.03
                rand_val = rng.random()

                if rand_val < p_skip:
                    responses[qid] = QuestionResponse(
                        question_id=qid,
                        questionnaire_code=SUPPORTED_QUESTIONNAIRE_CODE,
                        questionnaire_version=SUPPORTED_QUESTIONNAIRE_VERSION,
                        answer_status=ResponseStatus.SKIPPED,
                        normalized_answer=None,
                    )
                elif rand_val < p_skip + p_unresolved:
                    responses[qid] = QuestionResponse(
                        question_id=qid,
                        questionnaire_code=SUPPORTED_QUESTIONNAIRE_CODE,
                        questionnaire_version=SUPPORTED_QUESTIONNAIRE_VERSION,
                        answer_status=ResponseStatus.UNRESOLVED,
                        normalized_answer=None,
                    )
                else:
                    # Generate realistic synthetic distribution based on target
                    if target == ScreeningTarget.ASD:
                        if qid in ("SOC_01", "SOC_02", "COMM_01", "PLAY_01", "PLAY_02"):
                            p_yes = 0.20
                        elif qid in ("REP_01", "REP_02", "SENS_01"):
                            p_yes = 0.80
                        else:
                            p_yes = 0.50
                    elif target == ScreeningTarget.ADHD:
                        if qid in ("HYPER_01", "ATTN_01"):
                            p_yes = 0.85
                        elif qid in ("SOC_01", "COMM_01"):
                            p_yes = 0.75
                        else:
                            p_yes = 0.50
                    elif target == ScreeningTarget.ASD_ADHD:
                        if qid in ("SOC_01", "SOC_02", "COMM_01"):
                            p_yes = 0.25
                        elif qid in ("REP_01", "HYPER_01", "ATTN_01"):
                            p_yes = 0.80
                        else:
                            p_yes = 0.50
                    elif target == ScreeningTarget.NEITHER:
                        if qid in ("SOC_01", "SOC_02", "COMM_01", "PLAY_01", "PLAY_02"):
                            p_yes = 0.85
                        elif qid in ("REP_01", "HYPER_01"):
                            p_yes = 0.15
                        else:
                            p_yes = 0.40
                    else:  # UNCERTAIN
                        p_yes = 0.50

                    ans_r = rng.random()
                    if ans_r < p_yes:
                        ans = "YES"
                    elif ans_r < p_yes + 0.15:
                        ans = "SOMETIMES"
                    else:
                        ans = "NO"

                    responses[qid] = QuestionResponse(
                        question_id=qid,
                        questionnaire_code=SUPPORTED_QUESTIONNAIRE_CODE,
                        questionnaire_version=SUPPORTED_QUESTIONNAIRE_VERSION,
                        answer_status=ResponseStatus.ANSWERED,
                        normalized_answer=ans,
                    )

            record = ResearchAssessmentRecord(
                pseudo_assessment_id=assessment_id,
                pseudo_child_id=child_id,
                questionnaire_code=SUPPORTED_QUESTIONNAIRE_CODE,
                questionnaire_version=SUPPORTED_QUESTIONNAIRE_VERSION,
                age_months=age,
                presenting_concerns=concerns,
                responses=responses,
                reference_label=target,
                label_provenance="SYNTHETIC_RESEARCH_DATASET_NONCLINICAL",
                label_timestamp="2026-11-20T10:00:00Z",
                research_consent_verified=True,
                consent_code=RESEARCH_CONSENT_CODE,
                is_withdrawn=False,
                metadata={"synthetic": True, "assessment_index": a_idx},
            )
            records.append(record)

    return records


def group_aware_split(
    records: List[ResearchAssessmentRecord],
    test_size: float = 0.25,
    random_state: int = 42,
) -> Tuple[List[ResearchAssessmentRecord], List[ResearchAssessmentRecord]]:
    """
    Performs group-aware split on pseudo_child_id.
    Guarantees no assessments of the same child cross the train/test boundary.
    """
    groups = [r.pseudo_child_id for r in records]
    indices = np.arange(len(records))

    splitter = GroupShuffleSplit(n_splits=1, test_size=test_size, random_state=random_state)
    train_idx, test_idx = next(splitter.split(indices, groups=groups))

    train_records = [records[i] for i in train_idx]
    test_records = [records[i] for i in test_idx]

    # Verify partition isolation
    train_children: Set[str] = {r.pseudo_child_id for r in train_records}
    test_children: Set[str] = {r.pseudo_child_id for r in test_records}
    overlap = train_children.intersection(test_children)
    if overlap:
        raise ValueError(f"CRITICAL TARGET LEAKAGE: {len(overlap)} child IDs cross partition boundary!")

    return train_records, test_records
