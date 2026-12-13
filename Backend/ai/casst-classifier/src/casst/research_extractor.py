"""
Secure Research Data Extraction and Pseudonymization Pipeline.
Enforces research-specific consent verification, withdrawal exclusions, and strict PII separation.
"""

import hashlib
import json
import logging
from typing import Any, Dict, List, Optional, Tuple

from .schemas import (
    CANONICAL_QUESTION_IDS,
    CANONICAL_PRESENTING_CONCERNS,
    RESEARCH_CONSENT_CODE,
    SUPPORTED_QUESTIONNAIRE_CODE,
    SUPPORTED_QUESTIONNAIRE_VERSION,
    QuestionResponse,
    ResearchAssessmentRecord,
    ResponseStatus,
    ScreeningTarget,
)

logger = logging.getLogger(__name__)


class ResearchConsentError(PermissionError):
    """Raised when research data extraction is attempted without research consent."""
    pass


class ResearchExtractor:
    """
    Extracts research records with irreversible pseudonymization and consent enforcement.
    """

    def __init__(self, salt: str = "neurodetect_casst_research_salt_2026"):
        self.salt = salt

    def pseudonymize_identifier(self, prefix: str, raw_id: str) -> str:
        """One-way salted cryptographic hashing for research pseudo-IDs."""
        if not raw_id:
            raise ValueError("raw_id cannot be empty for pseudonymization")
        hasher = hashlib.sha256()
        hasher.update((self.salt + ":" + prefix + ":" + str(raw_id)).encode("utf-8"))
        return f"{prefix}_{hasher.hexdigest()[:16]}"

    def parse_assessment_snapshot(
        self,
        snapshot_payload: Dict[str, Any],
        consent_info: Dict[str, Any],
        clinical_review: Optional[Dict[str, Any]] = None,
    ) -> ResearchAssessmentRecord:
        """
        Parses an immutable assessment snapshot and enforces governance rules:
        1. Checks research-specific consent (not merely clinical intake consent).
        2. Rejects withdrawn consent.
        3. Pseudonymizes references.
        4. Excludes identifiable text, audio, and conversational transcripts.
        """
        # 1. Verify research-specific consent
        consent_code = consent_info.get("consent_code")
        is_active = consent_info.get("is_active", False)
        is_withdrawn = consent_info.get("is_withdrawn", False) or consent_info.get("revoked_at") is not None

        if is_withdrawn:
            raise ResearchConsentError("Consent has been withdrawn for this participant. Extraction prohibited.")

        if consent_code != RESEARCH_CONSENT_CODE or not is_active:
            raise ResearchConsentError(
                f"Missing or invalid research-specific consent. Required '{RESEARCH_CONSENT_CODE}', got '{consent_code}'."
            )

        # 2. Extract assessment metadata
        asm_node = snapshot_payload.get("assessment", {})
        raw_assessment_id = asm_node.get("assessmentId") or snapshot_payload.get("assessmentId")
        raw_participant_ref = asm_node.get("participantReference") or snapshot_payload.get("participantReference")

        if not raw_assessment_id or not raw_participant_ref:
            raise ValueError("Assessment snapshot missing assessmentId or participantReference.")

        pseudo_assessment_id = self.pseudonymize_identifier("asm", str(raw_assessment_id))
        pseudo_child_id = self.pseudonymize_identifier("child", str(raw_participant_ref))

        # Check questionnaire version
        q_versions = asm_node.get("questionnaireVersions", {})
        q_code = SUPPORTED_QUESTIONNAIRE_CODE
        q_version = q_versions.get(q_code, SUPPORTED_QUESTIONNAIRE_VERSION)

        age_months = asm_node.get("ageMonths")
        if age_months is not None:
            try:
                age_months = int(age_months)
            except (ValueError, TypeError):
                age_months = None

        presenting_concerns = [
            c for c in asm_node.get("presentingConcerns", [])
            if c in CANONICAL_PRESENTING_CONCERNS
        ]

        # 3. Parse responses with strict missing-data semantics
        responses: Dict[str, QuestionResponse] = {}
        for item in snapshot_payload.get("responses", []):
            q_info = item.get("question", {})
            q_id = q_info.get("questionId")
            if not q_id:
                continue

            status_str = item.get("answerStatus", "ANSWERED")
            try:
                status = ResponseStatus(status_str)
            except ValueError:
                status = ResponseStatus.UNRESOLVED

            normalized = item.get("normalizedAnswer")
            if normalized:
                normalized = normalized.upper().strip()
                if normalized not in ("YES", "NO", "SOMETIMES"):
                    normalized = None

            responses[q_id] = QuestionResponse(
                question_id=q_id,
                questionnaire_code=q_info.get("questionnaireCode", q_code),
                questionnaire_version=q_info.get("questionnaireVersion", q_version),
                answer_status=status,
                normalized_answer=normalized,
            )

        # Fill in not-asked questions explicitly
        for q_id in CANONICAL_QUESTION_IDS:
            if q_id not in responses:
                responses[q_id] = QuestionResponse(
                    question_id=q_id,
                    questionnaire_code=q_code,
                    questionnaire_version=q_version,
                    answer_status=ResponseStatus.NOT_ASKED,
                    normalized_answer=None,
                )

        # 4. Extract independent reference label if available
        reference_label = None
        label_provenance = None
        label_timestamp = None

        if clinical_review:
            target_str = clinical_review.get("screeningReferenceCategory")
            if target_str:
                try:
                    reference_label = ScreeningTarget(target_str)
                    label_provenance = clinical_review.get("reviewerReference", "INDEPENDENT_CLINICIAN")
                    label_timestamp = clinical_review.get("approvedAt")
                except ValueError:
                    reference_label = ScreeningTarget.UNCERTAIN

        return ResearchAssessmentRecord(
            pseudo_assessment_id=pseudo_assessment_id,
            pseudo_child_id=pseudo_child_id,
            questionnaire_code=q_code,
            questionnaire_version=q_version,
            age_months=age_months,
            presenting_concerns=presenting_concerns,
            responses=responses,
            reference_label=reference_label,
            label_provenance=label_provenance,
            label_timestamp=label_timestamp,
            research_consent_verified=True,
            consent_code=consent_code,
            is_withdrawn=False,
            metadata={
                "data_provenance": "AUTHENTICATED_SERVICE_EXTRACTION",
                "schema_version": "1.0",
            },
        )
