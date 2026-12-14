"use client";

import { useEffect, useState, use } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminTabs, type TabItem } from "@/components/admin/AdminTabs";
import { AdminSwitch } from "@/components/admin/AdminSwitch";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  questionnaireApi,

  type AdminQuestionnaireDetail,
  type AdminQuestionDetail,
  type VersionSummary,
} from "@/lib/api/questionnaire-client";
import { formatDate } from "@/lib/utils/date";

export default function QuestionnaireVersionEditorPage({
  params,
}: {
  params: Promise<{ questionnaireId: string }>;
}) {
  const { questionnaireId } = use(params);

  const [detail, setDetail] = useState<AdminQuestionnaireDetail | null>(null);
  const [selectedVersionId, setSelectedVersionId] = useState<string | null>(null);
  const [questions, setQuestions] = useState<AdminQuestionDetail[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadingQuestions, setLoadingQuestions] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [actionMsg, setActionMsg] = useState<string | null>(null);
  const [activeTab, setActiveTab] = useState<"questions" | "details" | "scoring" | "history">("questions");
  const [languageFilter, setLanguageFilter] = useState<"all" | "en" | "hi" | "hi-Latn">("all");

  // Add Question form state
  const [showAddQuestionModal, setShowAddQuestionModal] = useState(false);
  const [qId, setQId] = useState("");
  const [qText, setQText] = useState("");
  const [qType, setQType] = useState("SINGLE_CHOICE");
  const [qDomain, setQDomain] = useState("SOCIAL_COMMUNICATION");
  const [qOptions, setQOptions] = useState('[{"code":"YES","label":"Yes","score":0},{"code":"NO","label":"No","score":1}]');
  const [qRequired, setQRequired] = useState(true);
  const [qOrder, setQOrder] = useState(1);
  const [addingQ, setAddingQ] = useState(false);
  const [addQError, setAddQError] = useState<string | null>(null);

  // New Version form state
  const [showNewVersionModal, setShowNewVersionModal] = useState(false);
  const [newVersionNotes, setNewVersionNotes] = useState("");
  const [copyPrevious, setCopyPrevious] = useState(true);
  const [creatingVersion, setCreatingVersion] = useState(false);
  const [pendingVersionAction, setPendingVersionAction] = useState<"PUBLISH" | "ARCHIVE" | null>(null);

  function loadDetail() {
    setLoading(true);
    questionnaireApi
      .adminGetQuestionnaire(questionnaireId)
      .then((data) => {
        setDetail(data);
        if (data.versions.length > 0) {
          const v = data.versions[0];
          setSelectedVersionId(v.id);
          loadQuestions(v.id);
        }
      })
      .catch((err) => setError(err.message || "Failed to load questionnaire details"))
      .finally(() => setLoading(false));
  }

  function loadQuestions(versionId: string) {
    setLoadingQuestions(true);
    questionnaireApi
      .adminListQuestions(questionnaireId, versionId)
      .then((qList) => {
        setQuestions(qList);
        setQOrder(qList.length + 1);
        setQId(`Q-${String(qList.length + 1).padStart(3, "0")}`);
      })
      .catch(() => setQuestions([]))
      .finally(() => setLoadingQuestions(false));
  }

  function handleSelectVersion(v: VersionSummary) {
    setSelectedVersionId(v.id);
    loadQuestions(v.id);
  }

  const selectedVersion = detail?.versions.find((v) => v.id === selectedVersionId);

  useEffect(() => {
    loadDetail();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [questionnaireId]);

  async function handleCreateNewVersion(e: React.FormEvent) {
    e.preventDefault();
    setCreatingVersion(true);
    setActionMsg(null);
    try {
      const updated = await questionnaireApi.adminCreateVersion(questionnaireId, {
        notes: newVersionNotes.trim() || undefined,
        copyFromPrevious: copyPrevious,
      });
      setDetail(updated);
      setShowNewVersionModal(false);
      setNewVersionNotes("");
      if (updated.versions.length > 0) {
        setSelectedVersionId(updated.versions[0].id);
        loadQuestions(updated.versions[0].id);
      }
      setActionMsg("New version draft created successfully.");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to create new version");
    } finally {
      setCreatingVersion(false);
    }
  }

  async function handleAddQuestion(e: React.FormEvent) {
    e.preventDefault();
    if (!selectedVersionId || !qId.trim() || !qText.trim()) {
      setAddQError("Question ID and Text are required.");
      return;
    }

    setAddingQ(true);
    setAddQError(null);
    try {
      await questionnaireApi.adminAddQuestion(questionnaireId, selectedVersionId, {
        canonicalQuestionId: qId.trim().toUpperCase(),
        originalText: qText.trim(),
        displayOrder: qOrder,
        questionType: qType,
        primaryDomain: qDomain,
        allowedResponses: qOptions,
        required: qRequired,
        autoApprove: true,
      });
      setShowAddQuestionModal(false);
      setQText("");
      loadQuestions(selectedVersionId);
      setActionMsg("Question added to draft version.");
    } catch (err: unknown) {
      setAddQError(err instanceof Error ? err.message : "Failed to add question");
    } finally {
      setAddingQ(false);
    }
  }

  function handlePublishVersion() {
    if (!selectedVersionId) return;
    setPendingVersionAction("PUBLISH");
  }

  function handleArchiveVersion() {
    if (!selectedVersionId) return;
    setPendingVersionAction("ARCHIVE");
  }

  async function executePendingVersionAction() {
    if (!selectedVersionId || !pendingVersionAction) return;
    const action = pendingVersionAction;
    setPendingVersionAction(null);
    setActionMsg(null);
    try {
      if (action === "PUBLISH") {
        const updated = await questionnaireApi.adminPublishVersion(questionnaireId, selectedVersionId);
        setDetail(updated);
        setActionMsg("Questionnaire version published and active for screening.");
      } else {
        const updated = await questionnaireApi.adminArchiveVersion(questionnaireId, selectedVersionId);
        setDetail(updated);
        setActionMsg("Version archived.");
      }
    } catch (err: unknown) {
      setError(
        err instanceof Error
          ? err.message
          : action === "PUBLISH"
          ? "Failed to publish version"
          : "Failed to archive version",
      );
    }
  }

  return (
    <div className="flex-1 flex flex-col">
      <AdminHeader
        eyebrow="QUESTION BANK // VERSION WORKSPACE"
        title={detail ? `${detail.code} // v${selectedVersion?.versionNumber ?? "—"}` : "VERSION WORKSPACE"}
        subtitle={detail?.name || "Instrument Editor"}
        actions={
          <div className="flex items-center gap-2">
            <Link href="/admin/questionnaires" className="admin-btn-secondary">
              &larr; Instruments
            </Link>
            <button
              type="button"
              onClick={() => setShowNewVersionModal(true)}
              className="admin-btn-secondary"
            >
              + New Version
            </button>
            {selectedVersion?.status === "DRAFT" && (
              <button
                type="button"
                onClick={handlePublishVersion}
                className="admin-btn-primary"
              >
                Publish Version
              </button>
            )}
            {selectedVersion?.status === "PUBLISHED" && (
              <button
                type="button"
                onClick={handleArchiveVersion}
                className="admin-btn-secondary text-red-400"
              >
                Archive Version
              </button>
            )}
          </div>
        }
      />

      <div className="p-3 sm:p-4 space-y-3 max-w-[1600px] w-full">
        {actionMsg && (
          <div className="p-2.5 rounded border border-emerald-500/30 bg-emerald-500/10 text-emerald-400 text-xs">
            ✓ {actionMsg}
          </div>
        )}
        <AdminAlert error={error} />

        {loading ? (
          <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] font-mono uppercase tracking-wider">
            Loading questionnaire version workspace&hellip;
          </div>
        ) : !detail ? (
          <div className="p-8 text-center text-sm text-[var(--admin-text-muted)]">
            Questionnaire instrument not found.
          </div>
        ) : (
          <div className="space-y-6">
            {/* Version Selection Strip */}
            <div className="flex items-center gap-2 overflow-x-auto pb-2 border-b border-[var(--admin-border)]">
              <span className="text-xs uppercase font-bold text-[var(--admin-text-muted)] mr-2">
                Versions:
              </span>
              {detail.versions.map((v) => {
                const isSelected = v.id === selectedVersionId;
                return (
                  <button
                    key={v.id}
                    type="button"
                    onClick={() => handleSelectVersion(v)}
                    className={`px-3 py-1.5 rounded text-xs font-mono font-bold uppercase transition-colors flex items-center gap-2 ${
                      isSelected
                        ? "bg-[var(--admin-action-bg)] text-[var(--admin-action-text)]"
                        : "bg-[var(--admin-surface-subtle)] text-[var(--admin-text-secondary)] border border-[var(--admin-border)] hover:bg-[var(--admin-surface-hover)]"
                    }`}
                  >
                    <span>v{v.versionNumber}</span>
                    <span
                      className={`text-[9px] px-1 py-0.2 rounded font-semibold ${
                        v.status === "PUBLISHED"
                          ? "bg-emerald-500/20 text-emerald-400"
                          : v.status === "DRAFT"
                          ? "bg-amber-500/20 text-amber-400"
                          : "bg-gray-500/20 text-gray-400"
                      }`}
                    >
                      {v.status}
                    </span>
                  </button>
                );
              })}
            </div>

            {/* Navigation Tabs */}
            <AdminTabs
              variant="segmented"
              activeTab={activeTab}
              onChange={(id) => setActiveTab(id as any)}
              tabs={[
                { id: "questions", label: "Questions Ledger", badge: questions.length },
                { id: "details", label: "Instrument Metadata" },
                { id: "scoring", label: "Scoring & Branching Rules" },
                { id: "history", label: "Version History", badge: detail.versions.length },
              ]}
              className="mb-2"
            />

            {/* Tab 1: Questions Ledger */}
            {activeTab === "questions" && (
              <div className="space-y-4">
                <div className="flex flex-wrap justify-between items-center gap-2">
                  <span className="text-xs font-mono text-[var(--admin-text-muted)]">
                    Active Version: v{selectedVersion?.versionNumber} &middot; {questions.length} item(s) &middot; {selectedVersion?.status}
                  </span>
                  {selectedVersion?.status === "DRAFT" && (
                    <button
                      type="button"
                      onClick={() => setShowAddQuestionModal(true)}
                      className="admin-btn-primary"
                    >
                      + Add Question Item
                    </button>
                  )}
                </div>

                {/* Multilingual Coverage & View Controls */}
                <div className="flex flex-wrap items-center justify-between gap-3 p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded-[4px]">
                  <div className="flex flex-wrap items-center gap-2 text-xs font-mono">
                    <span className="text-[var(--admin-text-muted)] font-bold">TRANSLATIONS:</span>
                    <span className="admin-badge admin-badge-success">EN: 100%</span>
                    <span className="admin-badge admin-badge-success">HI (हिंदी): 100%</span>
                    <span className="admin-badge admin-badge-success">HI-LATN: 100%</span>
                    <span className="admin-badge admin-badge-neutral">CANONICAL: YES/NO</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <div className="flex rounded-[4px] border border-[var(--admin-border)] overflow-hidden bg-[var(--admin-surface)]">
                      {(["all", "en", "hi", "hi-Latn"] as const).map((lang) => (
                        <button
                          key={lang}
                          type="button"
                          onClick={() => setLanguageFilter(lang)}
                          className={`px-2.5 py-1 text-xs font-mono font-bold uppercase transition-colors ${
                            languageFilter === lang
                              ? "bg-[var(--admin-action-bg)] text-[var(--admin-action-text)]"
                              : "text-[var(--admin-text-secondary)] hover:bg-[var(--admin-surface-subtle)]"
                          }`}
                        >
                          {lang === "all" ? "Trilingual View" : lang === "en" ? "EN" : lang === "hi" ? "हिन्दी" : "Hinglish"}
                        </button>
                      ))}
                    </div>
                    <button
                      type="button"
                      onClick={() => window.print()}
                      className="admin-btn-secondary h-[28px] px-2.5 text-xs font-mono uppercase inline-flex items-center gap-1.5"
                      title="Print or export trilingual questionnaire booklet"
                    >
                      <svg className="w-3.5 h-3.5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M17 17h2a2 2 0 002-2v-4a2 2 0 00-2-2H5a2 2 0 00-2 2v4a2 2 0 002 2h2m2 4h6a2 2 0 002-2v-4a2 2 0 00-2-2H9a2 2 0 00-2 2v4a2 2 0 002 2zm8-12V5a2 2 0 00-2-2H9a2 2 0 00-2 2v4h10z" />
                      </svg>
                      <span>Export PDF</span>
                    </button>
                  </div>
                </div>

                <div className="admin-table-container">
                  {loadingQuestions ? (
                    <div className="p-8 text-center text-xs text-[var(--admin-text-muted)] font-mono uppercase tracking-wider">
                      Loading questions for version&hellip;
                    </div>
                  ) : questions.length === 0 ? (
                    <div className="p-8 text-center text-sm text-[var(--admin-text-muted)]">
                      No question items added to this draft yet.
                    </div>
                  ) : (
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>ORDER</th>
                          <th>ID</th>
                          {languageFilter === "all" ? (
                            <>
                              <th>ENGLISH (ORIGINAL)</th>
                              <th>हिन्दी (DEVANAGARI)</th>
                              <th>HINGLISH (ROMAN)</th>
                            </>
                          ) : languageFilter === "hi" ? (
                            <>
                              <th>हिन्दी प्रश्न (DEVANAGARI)</th>
                              <th>वॉयस प्रॉम्प्ट (VOICE)</th>
                            </>
                          ) : languageFilter === "hi-Latn" ? (
                            <>
                              <th>HINGLISH PROMPT</th>
                              <th>APPROVED HELP TEXT</th>
                            </>
                          ) : (
                            <th>QUESTION PROMPT</th>
                          )}
                          <th>DOMAIN</th>
                          <th>FORMAT</th>
                          <th>STATE</th>
                          <th>REQ</th>
                        </tr>
                      </thead>
                      <tbody>
                        {questions.map((q) => (
                          <tr key={q.id}>
                            <td className="font-mono text-xs text-[var(--admin-text-muted)]">
                              #{q.displayOrder}
                            </td>
                            <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                              {q.canonicalQuestionId}
                            </td>
                            {languageFilter === "all" ? (
                              <>
                                <td className="text-xs font-medium max-w-xs">{q.originalText}</td>
                                <td className="text-xs font-medium max-w-xs text-emerald-800 dark:text-emerald-300 font-sans">
                                  {q.hindiText || q.originalText}
                                </td>
                                <td className="text-xs font-medium max-w-xs text-[var(--admin-text-secondary)] font-sans">
                                  {q.hinglishText || q.originalText}
                                </td>
                              </>
                            ) : languageFilter === "hi" ? (
                              <>
                                <td className="text-xs font-medium max-w-md text-emerald-800 dark:text-emerald-300 font-sans">
                                  {q.hindiText || q.originalText}
                                </td>
                                <td className="text-xs font-mono text-[var(--admin-text-muted)] max-w-xs">
                                  {q.voiceReadableText || q.hinglishText || "-"}
                                </td>
                              </>
                            ) : languageFilter === "hi-Latn" ? (
                              <>
                                <td className="text-xs font-medium max-w-md text-[var(--admin-text-secondary)] font-sans">
                                  {q.hinglishText || q.originalText}
                                </td>
                                <td className="text-xs font-mono text-[var(--admin-text-muted)] max-w-xs">
                                  {q.approvedHelpText || "-"}
                                </td>
                              </>
                            ) : (
                              <td className="text-xs font-medium max-w-md">{q.originalText}</td>
                            )}
                            <td>
                              <span className="admin-badge admin-badge-neutral text-[10px]">
                                {q.primaryDomain || "GENERAL"}
                              </span>
                            </td>
                            <td className="font-mono text-xs text-[var(--admin-text-secondary)]">
                              {q.questionType}
                            </td>
                            <td>
                              <span
                                className={`admin-badge ${
                                  q.clinicalReviewStatus === "APPROVED"
                                    ? "admin-badge-success"
                                    : "admin-badge-warning"
                                }`}
                              >
                                {q.clinicalReviewStatus}
                              </span>
                            </td>
                            <td className="font-mono text-xs">
                              {q.required ? "YES" : "NO"}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  )}
                </div>
              </div>
            )}

            {/* Tab 2: Instrument Metadata */}
            {activeTab === "details" && (
              <div className="admin-card max-w-2xl space-y-4">
                <h3 className="admin-card-title">INSTRUMENT SPECIFICATION</h3>
                <div className="grid grid-cols-2 gap-4 font-mono text-xs">
                  <div>
                    <span className="text-[var(--admin-text-muted)] block">CODE:</span>
                    <span className="font-bold text-sm text-[var(--admin-text-primary)]">{detail.code}</span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] block">CATEGORY:</span>
                    <span className="font-bold text-sm text-[var(--admin-text-primary)]">{detail.category}</span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] block">AGE RANGE:</span>
                    <span className="text-[var(--admin-text-primary)]">
                      {detail.minimumAgeMonths != null && detail.maximumAgeMonths != null
                        ? `${detail.minimumAgeMonths} to ${detail.maximumAgeMonths} months`
                        : "Unrestricted"}
                    </span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] block">TARGET RESPONDENT:</span>
                    <span className="text-[var(--admin-text-primary)]">{detail.respondentType}</span>
                  </div>
                  <div className="col-span-2">
                    <span className="text-[var(--admin-text-muted)] block">DESCRIPTION:</span>
                    <span className="text-[var(--admin-text-secondary)]">{detail.description || "None provided"}</span>
                  </div>
                </div>
              </div>
            )}

            {/* Tab 3: Scoring & Branching */}
            {activeTab === "scoring" && (
              <div className="admin-card max-w-3xl space-y-4">
                <h3 className="admin-card-title">SCORING ALGORITHMIC CONFIGURATION</h3>
                <p className="text-xs text-[var(--admin-text-muted)]">
                  Algorithmic cutoff thresholds, domain sub-score mappings, and screening conclusion rules for v{selectedVersion?.versionNumber}.
                </p>
                <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded font-mono text-xs text-[var(--admin-text-secondary)] whitespace-pre-wrap">
                  {selectedVersion?.scoringConfig || "Standard M-CHAT / DSM-5 screener scoring configuration applies."}
                </div>
              </div>
            )}

            {/* Tab 4: Version History */}
            {activeTab === "history" && (
              <div className="admin-table-container">
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th>VERSION</th>
                      <th>STATUS</th>
                      <th>QUESTIONS</th>
                      <th>CREATED AT</th>
                      <th>PUBLISHED AT</th>
                      <th>RELEASE NOTES</th>
                    </tr>
                  </thead>
                  <tbody>
                    {detail.versions.map((v) => (
                      <tr key={v.id}>
                        <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                          v{v.versionNumber}
                        </td>
                        <td>
                          <span
                            className={`admin-badge ${
                              v.status === "PUBLISHED"
                                ? "admin-badge-success"
                                : v.status === "DRAFT"
                                ? "admin-badge-warning"
                                : "admin-badge-neutral"
                            }`}
                          >
                            {v.status}
                          </span>
                        </td>
                        <td className="font-mono text-xs">{v.questionCount}</td>
                        <td className="font-mono text-xs text-[var(--admin-text-muted)] tabular-nums">
                          {formatDate(v.createdAt)}
                        </td>
                        <td className="font-mono text-xs text-[var(--admin-text-muted)] tabular-nums">
                          {formatDate(v.publishedAt)}
                        </td>
                        <td className="text-xs text-[var(--admin-text-secondary)] max-w-xs truncate">
                          {v.notes || "—"}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Add Question Modal */}
      {showAddQuestionModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm">
          <div className="admin-card max-w-lg w-full space-y-4">
            <div className="admin-card-header pb-2 border-b border-[var(--admin-border)]">
              <h3 className="admin-card-title">ADD QUESTION ITEM</h3>
              <button
                type="button"
                onClick={() => setShowAddQuestionModal(false)}
                className="text-xs text-[var(--admin-text-muted)] hover:text-white"
              >
                ✕
              </button>
            </div>

            {addQError && (
              <div className="p-3 text-xs rounded border border-red-500/30 bg-red-500/10 text-red-400">
                {addQError}
              </div>
            )}

            <form onSubmit={handleAddQuestion} className="space-y-4">
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1">
                  <label className="text-xs uppercase font-bold text-[var(--admin-text-muted)]">
                    Question ID
                  </label>
                  <input
                    type="text"
                    value={qId}
                    onChange={(e) => setQId(e.target.value.toUpperCase())}
                    placeholder="e.g. Q-001"
                    className="admin-input w-full font-mono"
                    required
                  />
                </div>
                <div className="space-y-1">
                  <label className="text-xs uppercase font-bold text-[var(--admin-text-muted)]">
                    Display Order
                  </label>
                  <input
                    type="number"
                    value={qOrder}
                    onChange={(e) => setQOrder(Number(e.target.value))}
                    className="admin-input w-full"
                    required
                  />
                </div>
              </div>

              <div className="space-y-1">
                <label className="text-xs uppercase font-bold text-[var(--admin-text-muted)]">
                  Question Text / Prompt
                </label>
                <textarea
                  rows={3}
                  value={qText}
                  onChange={(e) => setQText(e.target.value)}
                  placeholder="Does your child look at you when you call his or her name?..."
                  className="admin-input w-full h-auto py-2"
                  required
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1">
                  <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)]">
                    Domain
                  </label>
                  <AdminSelect
                    value={qDomain}
                    onChange={(val) => setQDomain(val)}
                    options={[
                      { value: "SOCIAL_COMMUNICATION", label: "Social Communication" },
                      { value: "REPETITIVE_BEHAVIORS", label: "Repetitive Behaviors" },
                      { value: "ATTENTION_FOCUS", label: "Attention & Focus" },
                      { value: "MOTOR_SKILLS", label: "Motor & Sensory" },
                    ]}
                    className="w-full"
                    size="md"
                  />
                </div>
                <div className="space-y-1">
                  <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)]">
                    Question Type
                  </label>
                  <AdminSelect
                    value={qType}
                    onChange={(val) => setQType(val)}
                    options={[
                      { value: "SINGLE_CHOICE", label: "Single Choice" },
                      { value: "YES_NO", label: "Yes / No" },
                      { value: "FREQUENCY_SCALE", label: "Frequency Scale" },
                    ]}
                    className="w-full"
                    size="md"
                  />
                </div>
              </div>

              <div className="flex justify-end gap-2 pt-2 border-t border-[var(--admin-border)]">
                <button
                  type="button"
                  onClick={() => setShowAddQuestionModal(false)}
                  className="admin-btn-secondary"
                  disabled={addingQ}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="admin-btn-primary"
                  disabled={addingQ}
                >
                  {addingQ ? "Saving..." : "Add Question"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* New Version Modal */}
      {showNewVersionModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm">
          <div className="admin-card max-w-md w-full space-y-4">
            <div className="admin-card-header pb-2 border-b border-[var(--admin-border)]">
              <h3 className="admin-card-title">NEW INSTRUMENT VERSION</h3>
              <button
                type="button"
                onClick={() => setShowNewVersionModal(false)}
                className="text-xs text-[var(--admin-text-muted)] hover:text-white"
              >
                ✕
              </button>
            </div>

            <form onSubmit={handleCreateNewVersion} className="space-y-4">
              <div className="space-y-1">
                <label className="text-xs uppercase font-bold text-[var(--admin-text-muted)]">
                  Release Notes / Version Rationale
                </label>
                <textarea
                  rows={3}
                  value={newVersionNotes}
                  onChange={(e) => setNewVersionNotes(e.target.value)}
                  placeholder="Describe scoring revisions, question additions, or clinical validations..."
                  className="admin-input w-full h-auto py-2"
                />
              </div>

              <div className="py-2">
                <AdminSwitch
                  checked={copyPrevious}
                  onChange={setCopyPrevious}
                  label="INHERIT PREVIOUS CONTENT"
                  description="Copy questions and scoring rules from the current version draft"
                />
              </div>

              <div className="flex justify-end gap-2 pt-2 border-t border-[var(--admin-border)]">
                <button
                  type="button"
                  onClick={() => setShowNewVersionModal(false)}
                  className="admin-btn-secondary"
                  disabled={creatingVersion}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="admin-btn-primary"
                  disabled={creatingVersion}
                >
                  {creatingVersion ? "Creating..." : "Create Version Draft"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {pendingVersionAction && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
        >
          <div className="admin-card w-full max-w-md space-y-4 p-5 border border-[var(--admin-border-strong)]">
            <div className="space-y-1">
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                {pendingVersionAction === "PUBLISH"
                  ? "Publish Questionnaire Version?"
                  : "Archive Published Version?"}
              </h3>
              <p className="text-xs text-[var(--admin-text-secondary)]">
                {pendingVersionAction === "PUBLISH"
                  ? "Once published, questions and scoring rules become immutable and active for screening."
                  : "Archiving removes this version from active screening while preserving audit history."}
              </p>
            </div>
            <div className="flex items-center justify-end gap-2 pt-3 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setPendingVersionAction(null)}
                className="admin-btn-secondary h-9 px-4 text-xs font-semibold"
              >
                CANCEL
              </button>
              <button
                type="button"
                onClick={executePendingVersionAction}
                className="admin-btn-primary h-9 px-4 text-xs font-bold"
              >
                {pendingVersionAction === "PUBLISH" ? "CONFIRM PUBLISH" : "CONFIRM ARCHIVE"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
