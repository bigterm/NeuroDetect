"""
Data contracts and schema definitions for the CASST Research Pipeline.
"""

from dataclasses import dataclass, field
from enum import Enum
from typing import Dict, List, Optional, Any


class ResponseStatus(str, Enum):
    ANSWERED = "ANSWERED"
    SKIPPED = "SKIPPED"
    NOT_ASKED = "NOT_ASKED"
    NOT_APPLICABLE = "NOT_APPLICABLE"
    UNRESOLVED = "UNRESOLVED"


class ScreeningTarget(str, Enum):
    ASD = "ASD"
    ADHD = "ADHD"
    ASD_ADHD = "ASD_ADHD"
    NEITHER = "NEITHER"
    UNCERTAIN = "UNCERTAIN"


# Canonical questions in standard screening instrument ND_CORE:v1
CANONICAL_QUESTION_IDS: List[str] = [
    "SOC_01",   # Responds to name with eye contact
    "SOC_02",   # Points to show interest / shared attention
    "COMM_01",  # Meaningful single words for desires
    "COMM_02",  # Interactive vocal turn-taking / babbling
    "REP_01",   # Repetitive motor mannerisms (flapping, spinning)
    "REP_02",   # Insistence on sameness / severe distress at transitions
    "PLAY_01",  # Functional / pretend play (dolls, miniature objects)
    "PLAY_02",  # Peer social interest and imitation
    "SENS_01",  # Adverse reactivity to everyday environmental sounds
    "SENS_02",  # Atypical visual/tactile sensory inspection
    "ATTN_01",  # Sustained attention in age-appropriate play
    "HYPER_01", # High motor restlessness / difficulty remaining seated
]

CANONICAL_PRESENTING_CONCERNS: List[str] = [
    "SPEECH_DELAY",
    "LIMITED_EYE_CONTACT",
    "BEHAVIORAL_CHALLENGES",
    "HYPERACTIVITY",
    "SENSORY_SENSITIVITY",
    "SOCIAL_INTERACTION",
]

SUPPORTED_QUESTIONNAIRE_CODE = "ND_CORE"
SUPPORTED_QUESTIONNAIRE_VERSION = 1
FEATURE_SCHEMA_VERSION = "casst_v1_deterministic"
RESEARCH_CONSENT_CODE = "PRECLINICAL_RESEARCH_EVALUATION_V2"


@dataclass(frozen=True)
class QuestionResponse:
    question_id: str
    questionnaire_code: str
    questionnaire_version: int
    answer_status: ResponseStatus
    normalized_answer: Optional[str] = None  # "YES", "NO", "SOMETIMES"


@dataclass(frozen=True)
class ResearchAssessmentRecord:
    pseudo_assessment_id: str
    pseudo_child_id: str
    questionnaire_code: str
    questionnaire_version: int
    age_months: Optional[int]
    presenting_concerns: List[str]
    responses: Dict[str, QuestionResponse]
    reference_label: Optional[ScreeningTarget] = None
    label_provenance: Optional[str] = None
    label_timestamp: Optional[str] = None
    research_consent_verified: bool = False
    consent_code: Optional[str] = None
    is_withdrawn: bool = False
    metadata: Dict[str, Any] = field(default_factory=dict)
