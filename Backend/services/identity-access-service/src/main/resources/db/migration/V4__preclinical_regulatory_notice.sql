-- Phase 9E: Pre-Clinical Regulatory & Synthetic Data Disclaimer

insert into consent_versions (id, code, version, title, content, text_sha256, effective_at, retired_at)
values (
    'b2c3d4e5-f6a7-8901-bcde-f12345678901',
    'PRECLINICAL_RESEARCH_EVALUATION_V2',
    2,
    'NeuroDetect Pre-Clinical Research and Screening Evaluation Consent',
    'REGULATORY AND CLINICAL DISCLAIMER:
NeuroDetect is an experimental clinical decision-support and developmental screening platform undergoing pre-clinical algorithmic validation. It does NOT provide a final medical diagnosis. All questionnaire interpretations and AI candidate suggestions must be reviewed and confirmed by an authorized, board-certified healthcare clinician.

RESTRICTION ON PROTECTED HEALTH INFORMATION (PHI):
This system is configured for research evaluation and pre-clinical operational validation. Caregivers and clinicians must NOT submit unredacted national identifiers or sensitive non-developmental medical history.

INTENDED USE:
Data collected via this platform is processed locally and privately using self-hosted AI models to route validated developmental screeners. No personal health records are shared with commercial advertisers or external hosted LLM providers.

WITHDRAWAL:
Caregivers retain the statutory right to withdraw consent at any time. Withdrawal immediately revokes clinician access and blocks further questionnaire intake.',
    'd8e8fca2dc645169a9e32a67a030b49f2b84f3e6918d3618de42a22be220f17b',
    now(),
    null
) on conflict (code, version) do update
set title = excluded.title, content = excluded.content;
