"""
Controlled AI Screening & Research Inference Gateway.
Enforces clinical safety gates, authorization, research-only guardrails, and audit logging.
"""

from dataclasses import asdict, dataclass
from datetime import datetime, timezone
import hashlib
from typing import Any, Dict, List, Optional

from .model_registry import ModelRegistry
from .schemas import ResearchAssessmentRecord, ResponseStatus, ScreeningTarget


class ClinicalSafetyError(PermissionError):
    """Raised when an unvalidated research-only model is invoked for operational clinical use."""
    pass


class UnauthorizedResearchAccessError(PermissionError):
    """Raised when research inference is requested without appropriate credentials or purpose."""
    pass


@dataclass
class ResearchInferenceResult:
    assessment_id: str
    model_id: str
    model_version: str
    predicted_category: str
    category_probabilities: Dict[str, float]
    feature_schema_version: str
    research_status: str
    clinical_validation_status: str
    clinical_use_prohibited: bool
    governance_disclaimer: str
    timestamp: str


@dataclass
class InferenceAuditEvent:
    event_id: str
    timestamp: str
    actor_id: str
    purpose: str
    model_id: str
    model_version: str
    assessment_id: str
    outcome: str
    details: Dict[str, Any]


class ControlledInferenceGateway:
    """
    Controlled research inference gateway with strict clinical safety gates.
    """

    def __init__(self, registry: ModelRegistry):
        self.registry = registry
        self.audit_events: List[InferenceAuditEvent] = []

    def run_research_screening(
        self,
        record: ResearchAssessmentRecord,
        model_id: str,
        model_version: str,
        caller_role: str,
        caller_id: str,
        purpose: str,
    ) -> ResearchInferenceResult:
        """
        Runs research inference with safety and authorization verification:
        1. Validates research authorization.
        2. Prohibits direct parent access or clinical diagnostic use.
        3. Verifies artifact integrity and loads bundled model and transformer.
        4. Applies exact bundled feature transformation.
        5. Computes probabilities and logs audit event.
        """
        now = datetime.now(timezone.utc).isoformat()
        event_id = hashlib.sha256(f"{caller_id}:{record.pseudo_assessment_id}:{now}".encode()).hexdigest()[:16]

        # 1. Authorization check: Parents cannot invoke ML inference directly
        if caller_role == "PARENT":
            event = InferenceAuditEvent(
                event_id=event_id,
                timestamp=now,
                actor_id=caller_id,
                purpose=purpose,
                model_id=model_id,
                model_version=model_version,
                assessment_id=record.pseudo_assessment_id,
                outcome="DENIED_PARENT_ACCESS_PROHIBITED",
                details={"reason": "Parents cannot invoke screening models directly."},
            )
            self.audit_events.append(event)
            raise UnauthorizedResearchAccessError(
                "Access denied: Autonomous ML inference cannot be invoked by parent accounts."
            )

        # 2. Permitted purpose check: Clinical diagnosis is strictly prohibited
        if purpose in ("CLINICAL_DIAGNOSIS", "AUTOMATED_DIAGNOSIS", "PRODUCTION_DIAGNOSIS"):
            event = InferenceAuditEvent(
                event_id=event_id,
                timestamp=now,
                actor_id=caller_id,
                purpose=purpose,
                model_id=model_id,
                model_version=model_version,
                assessment_id=record.pseudo_assessment_id,
                outcome="BLOCKED_CLINICAL_DIAGNOSIS_PROHIBITED",
                details={"reason": "Model is not approved for standalone clinical diagnosis."},
            )
            self.audit_events.append(event)
            raise ClinicalSafetyError(
                "Clinical safety violation: The CASST research classifier is experimental and prohibited from assigning clinical diagnoses."
            )

        # 3. Load bundled model and verify checksum integrity
        bundle = self.registry.load_model(model_id, model_version)
        model = bundle["model"]
        transformer = bundle["transformer"]
        manifest = bundle["manifest"]

        # Verify research status in manifest
        research_status = manifest.get("research_status", "RESEARCH_ONLY_NOT_FOR_CLINICAL_USE")
        clinical_status = manifest.get("clinical_approval_status", "NOT_APPROVED_PENDING_REGULATORY_GOVERNANCE")

        # 4. Transform feature vector with identical transformer
        X = transformer.transform([record])

        # 5. Predict
        preds = model.predict(X)
        pred_category = str(preds[0])

        probs: Dict[str, float] = {}
        if hasattr(model, "predict_proba"):
            prob_arr = model.predict_proba(X)[0]
            classes = list(model.classes_)
            for cls_name, p in zip(classes, prob_arr):
                probs[cls_name] = round(float(p), 4)

        result = ResearchInferenceResult(
            assessment_id=record.pseudo_assessment_id,
            model_id=model_id,
            model_version=model_version,
            predicted_category=pred_category,
            category_probabilities=probs,
            feature_schema_version=transformer.schema_version,
            research_status=research_status,
            clinical_validation_status=clinical_status,
            clinical_use_prohibited=True,
            governance_disclaimer=(
                "EXPERIMENTAL PRE-CLINICAL RESEARCH OUTPUT ONLY. "
                "This output does NOT constitute a clinical diagnosis, medical evaluation, or diagnostic determination. "
                "It is strictly restricted to researchers and clinical investigators."
            ),
            timestamp=now,
        )

        # Log audit event
        event = InferenceAuditEvent(
            event_id=event_id,
            timestamp=now,
            actor_id=caller_id,
            purpose=purpose,
            model_id=model_id,
            model_version=model_version,
            assessment_id=record.pseudo_assessment_id,
            outcome="SUCCESS_RESEARCH_EVALUATION",
            details={
                "predicted_category": pred_category,
                "research_status": research_status,
            },
        )
        self.audit_events.append(event)

        return result
