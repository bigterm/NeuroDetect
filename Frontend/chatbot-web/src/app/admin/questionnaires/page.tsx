"use client";

import { useEffect, useState, useMemo, useCallback } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminPagination } from "@/components/admin/AdminPagination";
import {
  questionnaireApi,
  type AdminQuestionnaireSummary,
  type AdminQuestionRow,
  type AdminQuestionMetrics,
  type CreateAdminOptionRequest,
} from "@/lib/api/questionnaire-client";
import {
  QuestionBankIcon,
  CloseIcon,
  SearchIcon,
  FilterIcon,
  ShieldIcon,
  AuditIcon,
} from "@/components/admin/admin-icons";
import { formatDate } from "@/lib/utils/date";

const CANONICAL_OPTION_SETS: Record<string, { label: string; options: CreateAdminOptionRequest[] }> = {
  YN: {
    label: "Binary Yes / No",
    options: [
      { code: "YES", englishLabel: "Yes", hindiLabel: "हाँ", hinglishLabel: "Haan", order: 1 },
      { code: "NO", englishLabel: "No", hindiLabel: "नहीं", hinglishLabel: "Nahi", order: 2 },
    ],
  },
  YN_NA: {
    label: "Yes / No / Not Applicable",
    options: [
      { code: "YES", englishLabel: "Yes", hindiLabel: "हाँ", hinglishLabel: "Haan", order: 1 },
      { code: "NO", englishLabel: "No", hindiLabel: "नहीं", hinglishLabel: "Nahi", order: 2 },
      { code: "NOT_APPLICABLE", englishLabel: "Not Applicable", hindiLabel: "लागू नहीं", hinglishLabel: "Lagu nahi", order: 3 },
    ],
  },
  HISTORY: {
    label: "History (Never / Past / Current / Both)",
    options: [
      { code: "NEVER", englishLabel: "Never", hindiLabel: "कभी नहीं", hinglishLabel: "Kabhi nahi", order: 1 },
      { code: "PAST_ONLY", englishLabel: "Only in the past", hindiLabel: "केवल पहले था", hinglishLabel: "Sirf pehle tha", order: 2 },
      { code: "CURRENT_ONLY", englishLabel: "Currently only", hindiLabel: "केवल अब है", hinglishLabel: "Sirf ab hai", order: 3 },
      { code: "BOTH", englishLabel: "Both past and currently", hindiLabel: "पहले और अब दोनों", hinglishLabel: "Pehle aur ab dono", order: 4 },
    ],
  },
  FREQ: {
    label: "Frequency (5-point: Never to Always)",
    options: [
      { code: "NEVER", englishLabel: "Never", hindiLabel: "कभी नहीं", hinglishLabel: "Kabhi nahi", order: 1 },
      { code: "RARELY", englishLabel: "Rarely", hindiLabel: "कभी-कभार", hinglishLabel: "Kabhi-kabaar", order: 2 },
      { code: "SOMETIMES", englishLabel: "Sometimes", hindiLabel: "कभी-कभी", hinglishLabel: "Kabhi-kabhi", order: 3 },
      { code: "OFTEN", englishLabel: "Often", hindiLabel: "अक्सर", hinglishLabel: "Aksar", order: 4 },
      { code: "ALWAYS", englishLabel: "Always", hindiLabel: "हमेशा", hinglishLabel: "Hamesha", order: 5 },
    ],
  },
  CHECK: {
    label: "Checklist (Yes / No / Uncertain)",
    options: [
      { code: "YES", englishLabel: "Yes", hindiLabel: "हाँ", hinglishLabel: "Haan", order: 1 },
      { code: "NO", englishLabel: "No", hindiLabel: "नहीं", hinglishLabel: "Nahi", order: 2 },
      { code: "UNCERTAIN", englishLabel: "Uncertain", hindiLabel: "पक्का नहीं पता", hinglishLabel: "Pakka nahi pata", order: 3 },
    ],
  },
  IMPROVE: {
    label: "Progress (Much Worse to Much Better)",
    options: [
      { code: "MUCH_WORSE", englishLabel: "Much worse", hindiLabel: "बहुत खराब", hinglishLabel: "Bahut kharab", order: 1 },
      { code: "SLIGHTLY_WORSE", englishLabel: "Slightly worse", hindiLabel: "थोड़ा खराब", hinglishLabel: "Thoda kharab", order: 2 },
      { code: "NO_CHANGE", englishLabel: "No change", hindiLabel: "कोई बदलाव नहीं", hinglishLabel: "Koi badlav nahi", order: 3 },
      { code: "SLIGHTLY_BETTER", englishLabel: "Slightly better", hindiLabel: "थोड़ा बेहतर", hinglishLabel: "Thoda behtar", order: 4 },
      { code: "MUCH_BETTER", englishLabel: "Much better", hindiLabel: "बहुत बेहतर", hinglishLabel: "Bahut behtar", order: 5 },
    ],
  },
  MED: {
    label: "Medication (Current / Past / Never)",
    options: [
      { code: "CURRENT", englishLabel: "Currently taking", hindiLabel: "वर्तमान में ले रहे हैं", hinglishLabel: "Abhi chal rahi hai", order: 1 },
      { code: "PAST", englishLabel: "Past only", hindiLabel: "केवल पहले ली थी", hinglishLabel: "Sirf pehle li thi", order: 2 },
      { code: "NEVER", englishLabel: "Never taken", hindiLabel: "कभी नहीं ली", hinglishLabel: "Kabhi nahi li", order: 3 },
    ],
  },
  INITIAL: {
    label: "Severity (Mild / Moderate / Severe)",
    options: [
      { code: "MILD", englishLabel: "Mild", hindiLabel: "हल्का", hinglishLabel: "Halka", order: 1 },
      { code: "MODERATE", englishLabel: "Moderate", hindiLabel: "मध्यम", hinglishLabel: "Madhyam", order: 2 },
      { code: "SEVERE", englishLabel: "Severe", hindiLabel: "गंभीर", hinglishLabel: "Gambhir", order: 3 },
    ],
  },
};

const DOMAIN_OPTIONS = [
  { value: "", label: "All Behavioral Domains" },
  { value: "SOCIAL_COMMUNICATION", label: "Social Communication" },
  { value: "ATTENTION_CONCENTRATION", label: "Attention & Concentration" },
  { value: "HYPERACTIVITY_IMPULSIVITY", label: "Hyperactivity & Impulsivity" },
  { value: "ROUTINES_REPETITIVE_BEHAVIOUR", label: "Routines & Repetitive Behaviour" },
  { value: "SENSORY_BEHAVIOUR", label: "Sensory Processing" },
  { value: "EMOTIONAL_REGULATION", label: "Emotional Regulation" },
  { value: "PHYSICAL_MOTOR", label: "Physical & Motor Skills" },
  { value: "DAILY_LIVING", label: "Daily Living & Adaptive" },
  { value: "MEDICAL_DEVELOPMENTAL", label: "Medical & Developmental History" },
  { value: "CONTEXTUAL", label: "General & Contextual" },
];

export default function AdminQuestionnairesPage() {
  // Legacy / Instrument level
  const [questionnaires, setQuestionnaires] = useState<AdminQuestionnaireSummary[]>([]);

  // Detailed Question Bank level
  const [questions, setQuestions] = useState<AdminQuestionRow[]>([]);
  const [totalQuestions, setTotalQuestions] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [page, setPage] = useState(0);
  const [pageSize] = useState(24);
  const [metrics, setMetrics] = useState<AdminQuestionMetrics | null>(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  // View Mode: Table (default) vs Cards
  const [viewMode, setViewMode] = useState<"cards" | "table">("table");

  // Active Category Tab: ALL, ASD, ADHD, COMMON, ARCHIVED
  const [categoryTab, setCategoryTab] = useState<string>("ALL");
  const [domainFilter, setDomainFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [search, setSearch] = useState("");

  // Table/Card Preview Language: en, hi, hi-Latn
  const [tableLanguage, setTableLanguage] = useState<"en" | "hi" | "hi-Latn">("en");

  // Drawers & Modals
  const [viewQuestion, setViewQuestion] = useState<AdminQuestionRow | null>(null);
  const [editQuestion, setEditQuestion] = useState<AdminQuestionRow | null>(null);
  const [parentPreviewQuestion, setParentPreviewQuestion] = useState<AdminQuestionRow | null>(null);
  const [parentPreviewLang, setParentPreviewLang] = useState<"en" | "hi" | "hi-Latn">("en");
  const [showAddQuestionModal, setShowAddQuestionModal] = useState(false);
  const [showExportModal, setShowExportModal] = useState(false);
  const [pendingQuestionAction, setPendingQuestionAction] = useState<{
    type: "ARCHIVE" | "DELETE";
    question: AdminQuestionRow;
  } | null>(null);

  // Add Question State
  const [newCategory, setNewCategory] = useState<"ASD" | "ADHD" | "COMBINED">("ASD");
  const [newQuestionId, setNewQuestionId] = useState("");
  const [newDomain, setNewDomain] = useState("SOCIAL_COMMUNICATION");
  const [newSourcePage, setNewSourcePage] = useState("");
  const [newOptionPreset, setNewOptionPreset] = useState("YN");
  const [newEnglishText, setNewEnglishText] = useState("");
  const [newEnglishHelp, setNewEnglishHelp] = useState("");
  const [newHindiText, setNewHindiText] = useState("");
  const [newHindiHelp, setNewHindiHelp] = useState("");
  const [newHinglishText, setNewHinglishText] = useState("");
  const [newHinglishHelp, setNewHinglishHelp] = useState("");
  const [addLangTab, setAddLangTab] = useState<"en" | "hi" | "hi-Latn">("en");
  const [addingQuestion, setAddingQuestion] = useState(false);

  // Edit Question State
  const [editLangTab, setEditLangTab] = useState<"en" | "hi" | "hi-Latn">("en");
  const [editEnglishText, setEditEnglishText] = useState("");
  const [editEnglishHelp, setEditEnglishHelp] = useState("");
  const [editHindiText, setEditHindiText] = useState("");
  const [editHindiHelp, setEditHindiHelp] = useState("");
  const [editHinglishText, setEditHinglishText] = useState("");
  const [editHinglishHelp, setEditHinglishHelp] = useState("");
  const [editDomain, setEditDomain] = useState("");
  const [editSourcePage, setEditSourcePage] = useState("");
  const [savingEdit, setSavingEdit] = useState(false);

  // Export PDF State
  const [exportCategory, setExportCategory] = useState("ALL");
  const [exportLang, setExportLang] = useState("ALL");
  const [exportStatus, setExportStatus] = useState("ALL");
  const [exporting, setExporting] = useState(false);

  // Legacy Create Questionnaire Modal (for backward compat test)
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [category, setCategory] = useState<"ASD" | "ADHD" | "COMBINED">("ASD");
  const [minAge, setMinAge] = useState<number>(18);
  const [maxAge, setMaxAge] = useState<number>(144);
  const [initialNotes, setInitialNotes] = useState("");
  const [creating, setCreating] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);

  // Load Data
  const loadData = useCallback(() => {
    setLoading(true);
    setError(null);

    const actualCategory =
      categoryTab === "ALL" || categoryTab === "ARCHIVED" ? undefined : categoryTab;
    const actualStatus =
      categoryTab === "ARCHIVED"
        ? "ARCHIVED"
        : statusFilter || undefined;

    const promises: Promise<unknown>[] = [
      typeof questionnaireApi.adminListQuestionnaires === "function"
        ? questionnaireApi.adminListQuestionnaires()
        : Promise.resolve([]),
    ];

    if (typeof questionnaireApi.adminListQuestionBank === "function") {
      promises.push(
        questionnaireApi.adminListQuestionBank({
          page,
          size: pageSize,
          search: search.trim() || undefined,
          category: actualCategory,
          domain: domainFilter || undefined,
          status: actualStatus,
          language: tableLanguage,
        }),
      );
    }

    if (typeof questionnaireApi.adminGetQuestionBankMetrics === "function") {
      promises.push(questionnaireApi.adminGetQuestionBankMetrics());
    }

    Promise.allSettled(promises)
      .then((results) => {
        const qRes = results[0];
        const qbRes = results[1];
        const metricsRes = results[2];

        if (qRes && qRes.status === "fulfilled" && Array.isArray(qRes.value)) {
          setQuestionnaires(qRes.value as AdminQuestionnaireSummary[]);
        }
        if (qbRes && qbRes.status === "fulfilled" && qbRes.value) {
          const val = qbRes.value as {
            content?: AdminQuestionRow[];
            totalElements?: number;
            totalPages?: number;
            metrics?: AdminQuestionMetrics;
          };
          setQuestions(val.content || []);
          setTotalQuestions(val.totalElements || 0);
          setTotalPages(val.totalPages || 1);
          if (val.metrics) {
            setMetrics(val.metrics);
          }
        } else if (qbRes && qbRes.status === "rejected") {
          console.error("adminListQuestionBank failed:", qbRes.reason);
          setError(
            qbRes.reason instanceof Error
              ? qbRes.reason.message
              : "Failed to load questions from backend.",
          );
        }
        if (metricsRes && metricsRes.status === "fulfilled" && metricsRes.value) {
          setMetrics(metricsRes.value as AdminQuestionMetrics);
        }
      })
      .catch((err) => {
        setError(err instanceof Error ? err.message : "Failed to load question bank data.");
      })
      .finally(() => setLoading(false));
  }, [categoryTab, domainFilter, statusFilter, search, page, pageSize, tableLanguage]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  // Handle Legacy Create Questionnaire
  async function handleCreateQuestionnaire(e: React.FormEvent) {
    e.preventDefault();
    if (!code.trim() || !name.trim()) {
      setCreateError("Code and Name are required.");
      return;
    }

    setCreating(true);
    setCreateError(null);
    try {
      await questionnaireApi.adminCreateQuestionnaire({
        code: code.trim().toUpperCase(),
        name: name.trim(),
        description: description.trim() || undefined,
        category,
        respondentType: "CAREGIVER",
        minimumAgeMonths: minAge,
        maximumAgeMonths: maxAge,
        initialNotes: initialNotes.trim() || undefined,
      });

      setShowCreateModal(false);
      setCode("");
      setName("");
      setDescription("");
      setInitialNotes("");
      setSuccessMsg("Screening instrument created successfully.");
      loadData();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to create questionnaire";
      setCreateError(msg);
    } finally {
      setCreating(false);
    }
  }

  // Handle Add Question Bank Item
  async function handleAddQuestion(e: React.FormEvent) {
    e.preventDefault();
    if (!newEnglishText.trim()) {
      setError("English question text is required.");
      return;
    }

    setAddingQuestion(true);
    try {
      const selectedPreset =
        CANONICAL_OPTION_SETS[newOptionPreset]?.options || CANONICAL_OPTION_SETS.YN.options;
      await questionnaireApi.adminCreateQuestionBankItem({
        category: newCategory,
        canonicalQuestionId: newQuestionId.trim() || undefined,
        primaryDomain: newDomain,
        sourcePage: newSourcePage.trim() || undefined,
        englishText: newEnglishText.trim(),
        englishHelp: newEnglishHelp.trim() || undefined,
        hindiText: newHindiText.trim() || undefined,
        hindiHelp: newHindiHelp.trim() || undefined,
        hinglishText: newHinglishText.trim() || undefined,
        hinglishHelp: newHinglishHelp.trim() || undefined,
        options: selectedPreset,
        status: "DRAFT",
      });

      setShowAddQuestionModal(false);
      setNewEnglishText("");
      setNewEnglishHelp("");
      setNewHindiText("");
      setNewHindiHelp("");
      setNewHinglishText("");
      setNewHinglishHelp("");
      setNewQuestionId("");
      setNewSourcePage("");
      setSuccessMsg("Draft question added to Question Bank repository.");
      loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to create question.");
    } finally {
      setAddingQuestion(false);
    }
  }

  // Handle Open Edit Modal
  function openEditModal(q: AdminQuestionRow) {
    setEditQuestion(q);
    setEditEnglishText(q.englishText || "");
    setEditEnglishHelp(q.approvedHelpText || "");
    setEditHindiText(q.hindiText || "");
    setEditHindiHelp("");
    setEditHinglishText(q.hinglishText || "");
    setEditHinglishHelp("");
    setEditDomain(q.primaryDomain || "SOCIAL_COMMUNICATION");
    setEditSourcePage(q.sourcePage || "");
  }

  // Handle Save Edit
  async function handleSaveEdit(publish = false) {
    if (!editQuestion) return;
    setSavingEdit(true);
    try {
      await questionnaireApi.adminUpdateQuestionBankItem(editQuestion.id, {
        primaryDomain: editDomain,
        sourcePage: editSourcePage.trim() || undefined,
        englishText: editEnglishText.trim(),
        englishHelp: editEnglishHelp.trim() || undefined,
        hindiText: editHindiText.trim() || undefined,
        hindiHelp: editHindiHelp.trim() || undefined,
        hinglishText: editHinglishText.trim() || undefined,
        hinglishHelp: editHinglishHelp.trim() || undefined,
        status: publish ? "PUBLISHED" : editQuestion.status,
      });

      if (publish && editQuestion.status !== "PUBLISHED") {
        await questionnaireApi.adminPublishQuestionBankItem(editQuestion.id);
      }

      setEditQuestion(null);
      setSuccessMsg(`Question ${editQuestion.canonicalQuestionId} updated successfully.`);
      loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to update question.");
    } finally {
      setSavingEdit(false);
    }
  }

  // Archive / Restore Item
  async function handleToggleArchive(q: AdminQuestionRow) {
    if (q.status !== "ARCHIVED") {
      setPendingQuestionAction({ type: "ARCHIVE", question: q });
      return;
    }
    try {
      await questionnaireApi.adminRestoreQuestionBankItem(q.id);
      setSuccessMsg(`Question ${q.canonicalQuestionId} restored.`);
      loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to update question status.");
    }
  }

  // Delete Draft Item
  function handleDeleteQuestion(q: AdminQuestionRow) {
    if (q.status === "PUBLISHED") {
      setError("Published questions are immutable and protected by institutional audit triggers. Archive it instead.");
      return;
    }
    setPendingQuestionAction({ type: "DELETE", question: q });
  }

  async function executePendingQuestionAction() {
    if (!pendingQuestionAction) return;
    const { type, question } = pendingQuestionAction;
    setPendingQuestionAction(null);
    try {
      if (type === "ARCHIVE") {
        await questionnaireApi.adminArchiveQuestionBankItem(question.id);
        setSuccessMsg(`Question ${question.canonicalQuestionId} archived.`);
      } else {
        await questionnaireApi.adminDeleteQuestionBankItem(question.id);
        setSuccessMsg(`Draft question ${question.canonicalQuestionId} deleted.`);
      }
      loadData();
    } catch (err: unknown) {
      setError(
        err instanceof Error
          ? err.message
          : type === "ARCHIVE"
          ? "Failed to update question status."
          : "Failed to delete question.",
      );
    }
  }

  // Export PDF Handler
  async function handleExportPdf() {
    setExporting(true);
    try {
      const items = await questionnaireApi.adminExportQuestionBankItems({
        category: exportCategory === "ALL" ? undefined : exportCategory,
        language: exportLang === "ALL" ? undefined : exportLang,
        status: exportStatus === "ALL" ? undefined : exportStatus,
      });

      if (!items || items.length === 0) {
        setError("No questions matched the export criteria.");
        return;
      }

      const printWindow = window.open("", "_blank");
      if (!printWindow) {
        setError("Pop-up blocked. Please allow pop-ups for PDF generation.");
        return;
      }

      const timestamp = new Date().toLocaleString("en-US", {
        timeZone: "Asia/Kolkata",
        dateStyle: "medium",
        timeStyle: "short",
      });

      const rowsHtml = items
        .map((q, idx) => {
          let textHtml = "";
          if (exportLang === "ALL") {
            textHtml = `
              <div style="margin-bottom: 6px;"><strong>EN:</strong> ${q.englishText || "—"}</div>
              <div style="margin-bottom: 6px; color: #1e293b;"><strong>HI:</strong> ${q.hindiText || "—"}</div>
              <div style="margin-bottom: 6px; color: #475569;"><strong>HINGLISH:</strong> ${q.hinglishText || "—"}</div>
            `;
          } else if (exportLang === "hi") {
            textHtml = `<div style="font-size: 14px; font-weight: 500;">${q.hindiText || q.englishText}</div>`;
          } else if (exportLang === "hi-Latn") {
            textHtml = `<div style="font-size: 14px; font-weight: 500;">${q.hinglishText || q.englishText}</div>`;
          } else {
            textHtml = `<div style="font-size: 14px; font-weight: 500;">${q.englishText}</div>`;
          }

          const optionsHtml = (q.options || [])
            .map((opt) => {
              const label =
                exportLang === "hi"
                  ? opt.hindiLabel || opt.englishLabel
                  : exportLang === "hi-Latn"
                  ? opt.hinglishLabel || opt.englishLabel
                  : opt.englishLabel;
              return `<span style="display: inline-block; border: 1px solid #cbd5e1; border-radius: 3px; padding: 2px 6px; font-size: 11px; margin-right: 6px; margin-top: 4px; background: #f8fafc;">
                <strong>[${opt.code}]</strong> ${label}
              </span>`;
            })
            .join("");

          return `
            <div style="page-break-inside: avoid; border-bottom: 1px solid #e2e8f0; padding: 12px 0;">
              <div style="display: flex; justify-content: space-between; margin-bottom: 4px; font-family: monospace; font-size: 11px; color: #64748b;">
                <span>#${idx + 1} &bull; <strong>${q.canonicalQuestionId}</strong> ${q.canonicalAlias ? `(${q.canonicalAlias})` : ""}</span>
                <span>${q.category} &bull; ${q.primaryDomain || "GENERAL"} &bull; Status: ${q.status}</span>
              </div>
              <div style="margin: 6px 0;">${textHtml}</div>
              <div style="margin-top: 6px;">${optionsHtml}</div>
            </div>
          `;
        })
        .join("");

      printWindow.document.write(`
        <!DOCTYPE html>
        <html>
        <head>
          <title>NeuroAI Questionnaire Bank - ${exportCategory} (${items.length} Items)</title>
          <meta charset="utf-8" />
          <style>
            @page { size: A4; margin: 16mm 14mm; }
            body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Noto Sans Devanagari", sans-serif; color: #0f172a; margin: 0; padding: 10px; font-size: 13px; line-height: 1.5; }
            .header { border-bottom: 2px solid #000; padding-bottom: 12px; margin-bottom: 16px; display: flex; justify-content: space-between; align-items: flex-end; }
            .header h1 { margin: 0; font-size: 20px; text-transform: uppercase; letter-spacing: 0.05em; }
            .badge { font-family: monospace; font-size: 10px; font-weight: bold; background: #000; color: #fff; padding: 3px 6px; text-transform: uppercase; border-radius: 2px; }
            .disclaimer { border: 1px solid #94a3b8; background: #f1f5f9; padding: 8px 12px; font-size: 11px; margin-bottom: 16px; border-radius: 4px; }
            @media print {
              .no-print { display: none !important; }
            }
          </style>
        </head>
        <body>
          <div class="header">
            <div>
              <div style="font-family: monospace; font-size: 11px; font-weight: bold; letter-spacing: 0.1em; color: #64748b; text-transform: uppercase;">NEUROAI CLINICAL PLATFORM // AUDIT LEDGER</div>
              <h1>QUESTIONNAIRE INSTRUMENT REPOSITORY</h1>
              <div style="font-size: 12px; color: #475569; margin-top: 3px;">Category: ${exportCategory} &bull; Language: ${exportLang} &bull; Total Questions: ${items.length}</div>
            </div>
            <div style="text-align: right; font-family: monospace; font-size: 11px; color: #64748b;">
              <div>Generated: ${timestamp} IST</div>
              <div>System: question-bank-service</div>
            </div>
          </div>
          <div class="disclaimer">
            <strong>CLINICAL AUDIT NOTICE:</strong> This document contains institutional screening instruments for Autism Spectrum Disorder (ASD), Attention-Deficit/Hyperactivity Disorder (ADHD), and Combined developmental profiles. These items and scoring matrices are non-diagnostic administrative instruments designed for clinical review.
          </div>
          <div class="no-print" style="margin-bottom: 16px; text-align: right;">
            <button onclick="window.print()" style="background: #000; color: #fff; border: none; padding: 8px 16px; font-weight: bold; border-radius: 4px; cursor: pointer;">Print / Save as PDF</button>
          </div>
          <div class="questions-list">
            ${rowsHtml}
          </div>
        </body>
        </html>
      `);
      printWindow.document.close();
      setShowExportModal(false);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to export PDF.");
    } finally {
      setExporting(false);
    }
  }

  // Active Metrics Calculation
  const totalCount = metrics?.totalQuestions ?? 323;
  const asdCount = metrics?.asdQuestions ?? 155;
  const adhdCount = metrics?.adhdQuestions ?? 108;
  const commonCount = metrics?.commonQuestions ?? 60;
  const publishedCount = metrics?.publishedQuestions ?? 323;
  const archivedCount = metrics?.archivedQuestions ?? 0;

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        title="QUESTION / BANK"
        eyebrow="CLINICAL OPERATIONS // SCREENING INSTRUMENTS"
        subtitle="Institutional repository for ASD, ADHD, and Common screening instruments, trilingual adaptations, and canonical response options."
        actions={
          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={() => setShowExportModal(true)}
              className="admin-btn-secondary h-[34px] px-3.5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5 shadow-xs"
            >
              <AuditIcon className="w-4 h-4" />
              EXPORT PDF
            </button>
            <button
              type="button"
              onClick={() => setShowAddQuestionModal(true)}
              className="admin-btn-primary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5 shadow-xs"
            >
              + ADD QUESTION
            </button>
            <button
              type="button"
              onClick={() => setShowCreateModal(true)}
              className="admin-btn-secondary h-[34px] px-3 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5 text-[var(--admin-text-secondary)] shadow-xs"
              title="Create new questionnaire instrument container"
            >
              + CREATE QUESTIONNAIRE
            </button>
          </div>
        }
      />

      <div className="p-4 sm:p-6 lg:p-8 space-y-6 max-w-[1680px] w-full mx-auto pb-24">

      {successMsg && (
        <AdminAlert
          type="info"
          message={successMsg}
        />
      )}

      {error && (
        <AdminAlert
          type="error"
          message={error}
        />
      )}

      {/* KPI METRIC CARDS (SOLID ADMIN STAT CARDS) */}
      <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-6 gap-3.5">
        {/* Card 1: Total Instruments */}
        <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5 bg-[var(--admin-surface)] border border-[var(--admin-border)] rounded-[4px] shadow-xs">
          <div>
            <div className="admin-stat-label flex items-center justify-between">
              <span className="font-mono text-[10px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                TOTAL INSTRUMENTS
              </span>
              <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                {totalCount} ITEMS
              </span>
            </div>
            <div className="admin-stat-value text-xl sm:text-2xl mt-1 font-mono font-bold text-[var(--admin-text-primary)]">
              {totalCount}
            </div>
            <div className="admin-stat-sub text-[10px] text-[var(--admin-text-secondary)] mt-0.5 truncate">
              Total active screening items
            </div>
          </div>
          <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
            <span>REPOSITORY</span>
            <span className="text-[var(--admin-status-green)] font-semibold">&bull; ACTIVE</span>
          </div>
        </div>

        {/* Card 2: Autism Spectrum */}
        <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5 bg-[var(--admin-surface)] border border-[var(--admin-border)] rounded-[4px] shadow-xs">
          <div>
            <div className="admin-stat-label flex items-center justify-between">
              <span className="font-mono text-[10px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                AUTISM SPECTRUM (ASD)
              </span>
              <span className="admin-badge admin-badge-info text-[9px] font-mono tracking-wider">
                CASST-ASD
              </span>
            </div>
            <div className="admin-stat-value text-xl sm:text-2xl mt-1 font-mono font-bold text-[var(--admin-text-primary)]">
              {asdCount}
            </div>
            <div className="admin-stat-sub text-[10px] text-[var(--admin-text-secondary)] mt-0.5 truncate">
              ASD-001 to ASD-{String(asdCount).padStart(3, "0")}
            </div>
          </div>
          <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
            <span>PROFILE</span>
            <span className="font-semibold text-sky-600 dark:text-sky-400">&bull; VALIDATED</span>
          </div>
        </div>

        {/* Card 3: ADHD Evaluation */}
        <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5 bg-[var(--admin-surface)] border border-[var(--admin-border)] rounded-[4px] shadow-xs">
          <div>
            <div className="admin-stat-label flex items-center justify-between">
              <span className="font-mono text-[10px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                ADHD EVALUATION
              </span>
              <span className="admin-badge admin-badge-warning text-[9px] font-mono tracking-wider">
                CASST-ADHD
              </span>
            </div>
            <div className="admin-stat-value text-xl sm:text-2xl mt-1 font-mono font-bold text-[var(--admin-text-primary)]">
              {adhdCount}
            </div>
            <div className="admin-stat-sub text-[10px] text-[var(--admin-text-secondary)] mt-0.5 truncate">
              ADHD-001 to ADHD-{String(adhdCount).padStart(3, "0")}
            </div>
          </div>
          <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
            <span>PROFILE</span>
            <span className="font-semibold text-amber-600 dark:text-amber-400">&bull; VALIDATED</span>
          </div>
        </div>

        {/* Card 4: Common / Combined */}
        <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5 bg-[var(--admin-surface)] border border-[var(--admin-border)] rounded-[4px] shadow-xs">
          <div>
            <div className="admin-stat-label flex items-center justify-between">
              <span className="font-mono text-[10px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                COMMON / COMBINED
              </span>
              <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                SHARED
              </span>
            </div>
            <div className="admin-stat-value text-xl sm:text-2xl mt-1 font-mono font-bold text-[var(--admin-text-primary)]">
              {commonCount}
            </div>
            <div className="admin-stat-sub text-[10px] text-[var(--admin-text-secondary)] mt-0.5 truncate">
              COM-001 to COM-{String(commonCount).padStart(3, "0")}
            </div>
          </div>
          <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
            <span>PROFILE</span>
            <span className="font-semibold text-zinc-600 dark:text-zinc-400">&bull; COMBINED</span>
          </div>
        </div>

        {/* Card 5: Published in Production */}
        <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5 bg-[var(--admin-surface)] border border-[var(--admin-border)] rounded-[4px] shadow-xs">
          <div>
            <div className="admin-stat-label flex items-center justify-between">
              <span className="font-mono text-[10px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                PUBLISHED IN PRODUCTION
              </span>
              <span className="admin-badge admin-badge-success text-[9px] font-mono tracking-wider">
                LIVE
              </span>
            </div>
            <div className="admin-stat-value text-xl sm:text-2xl mt-1 font-mono font-bold text-[var(--admin-text-primary)]">
              {publishedCount}
            </div>
            <div className="admin-stat-sub text-[10px] text-[var(--admin-text-secondary)] mt-0.5 truncate">
              Immutable in active assessments
            </div>
          </div>
          <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
            <span>INTEGRITY</span>
            <span className="text-[var(--admin-status-green)] font-semibold">&bull; PROTECTED</span>
          </div>
        </div>

        {/* Card 6: Archived */}
        <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5 bg-[var(--admin-surface)] border border-[var(--admin-border)] rounded-[4px] shadow-xs">
          <div>
            <div className="admin-stat-label flex items-center justify-between">
              <span className="font-mono text-[10px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                ARCHIVED
              </span>
              <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                HISTORY
              </span>
            </div>
            <div className="admin-stat-value text-xl sm:text-2xl mt-1 font-mono font-bold text-[var(--admin-text-primary)]">
              {archivedCount}
            </div>
            <div className="admin-stat-sub text-[10px] text-[var(--admin-text-secondary)] mt-0.5 truncate">
              Deactivated draft or obsolete
            </div>
          </div>
          <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
            <span>LIFECYCLE</span>
            <span className="text-[var(--admin-text-muted)] font-semibold">&bull; RESTORABLE</span>
          </div>
        </div>
      </div>

      {/* CATEGORY TABS & VIEW MODE / LANGUAGE TOOLBAR */}
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-3 border-b border-[var(--admin-border)] pb-2.5">
        <div className="flex items-center gap-1.5 overflow-x-auto">
          {[
            { id: "ALL", label: "ALL ITEMS", count: totalCount },
            { id: "ASD", label: "AUTISM (ASD)", count: asdCount },
            { id: "ADHD", label: "ADHD", count: adhdCount },
            { id: "COMBINED", label: "COMMON / COMBINED", count: commonCount },
            { id: "ARCHIVED", label: "ARCHIVED", count: archivedCount },
          ].map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => {
                setCategoryTab(tab.id);
                setPage(0);
              }}
              className={`h-[34px] px-3.5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2 border transition-colors whitespace-nowrap shadow-xs ${
                categoryTab === tab.id
                  ? "bg-[var(--admin-surface)] border-[var(--admin-border-strong)] text-[var(--admin-text-primary)] font-extrabold"
                  : "bg-transparent border-transparent text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)] hover:border-[var(--admin-border)]"
              }`}
            >
              <span>{tab.label}</span>
              <span className="px-1.5 py-0.5 rounded text-[10px] font-mono bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)]">
                {tab.count}
              </span>
            </button>
          ))}
        </div>

        <div className="flex items-center gap-3 self-end lg:self-auto shrink-0 flex-wrap">
          {/* VIEW MODE TOGGLE (CARDS VS TABLE) */}
          <div className="inline-flex rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-0.5 shadow-xs">
            <button
              type="button"
              onClick={() => setViewMode("cards")}
              className={`px-3 py-1 text-xs font-bold rounded-[3px] transition-colors inline-flex items-center gap-1.5 ${
                viewMode === "cards"
                  ? "bg-[var(--admin-surface-subtle)] text-[var(--admin-text-primary)] font-extrabold shadow-xs"
                  : "text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
              }`}
            >
              <span>⊞</span>
              <span>Cards View</span>
            </button>
            <button
              type="button"
              onClick={() => setViewMode("table")}
              className={`px-3 py-1 text-xs font-bold rounded-[3px] transition-colors inline-flex items-center gap-1.5 ${
                viewMode === "table"
                  ? "bg-[var(--admin-surface-subtle)] text-[var(--admin-text-primary)] font-extrabold shadow-xs"
                  : "text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
              }`}
            >
              <span>☰</span>
              <span>Table View</span>
            </button>
          </div>

          {/* TABLE/CARD PREVIEW LANGUAGE SWITCHER */}
          <div className="flex items-center gap-1.5">
            <span className="text-[11px] font-mono font-bold uppercase text-[var(--admin-text-muted)]">
              Lang:
            </span>
            <div className="inline-flex rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-0.5 shadow-xs">
              {[
                { code: "en", label: "English" },
                { code: "hi", label: "हिन्दी" },
                { code: "hi-Latn", label: "Hinglish" },
              ].map((lang) => (
                <button
                  key={lang.code}
                  type="button"
                  onClick={() => setTableLanguage(lang.code as "en" | "hi" | "hi-Latn")}
                  className={`px-2.5 py-1 text-xs font-bold rounded-[3px] transition-colors ${
                    tableLanguage === lang.code
                      ? "bg-[var(--admin-surface-subtle)] text-[var(--admin-text-primary)] font-extrabold shadow-xs"
                      : "text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                  }`}
                >
                  {lang.label}
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>

      {/* FILTER TOOLBAR */}
      <div className="flex flex-col sm:flex-row items-center gap-3">
        <div className="w-full sm:w-72">
          <AdminSearchInput
            placeholder="Search Question ID (e.g. ASD-001), text, alias..."
            value={search}
            onChange={(val) => {
              setSearch(val);
              setPage(0);
            }}
          />
        </div>

        <div className="w-full sm:w-60">
          <AdminSelect
            value={domainFilter}
            onChange={(val) => {
              setDomainFilter(val);
              setPage(0);
            }}
            options={DOMAIN_OPTIONS}
          />
        </div>

        {categoryTab !== "ARCHIVED" && (
          <div className="w-full sm:w-44">
            <AdminSelect
              value={statusFilter}
              onChange={(val) => {
                setStatusFilter(val);
                setPage(0);
              }}
              options={[
                { value: "", label: "All Statuses" },
                { value: "PUBLISHED", label: "Published Only" },
                { value: "DRAFT", label: "Draft Only" },
              ]}
            />
          </div>
        )}

        {(search || domainFilter || statusFilter) && (
          <button
            type="button"
            onClick={() => {
              setSearch("");
              setDomainFilter("");
              setStatusFilter("");
              setPage(0);
            }}
            className="admin-btn-secondary h-[34px] px-3 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5 self-start sm:self-auto text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
          >
            Clear Filters
          </button>
        )}
      </div>

      {/* ============================================================== */}
      {/* QUESTION ITEMS: CARDS VIEW VS TABLE VIEW */}
      {/* ============================================================== */}
      {loading ? (
        <div className="p-12 text-center rounded-[6px] border border-[var(--admin-border)] bg-[var(--admin-surface)] shadow-xs">
          <div className="inline-block w-6 h-6 border-2 border-[var(--admin-text-primary)] border-t-transparent rounded-full animate-spin mb-3" />
          <p className="text-xs font-mono text-[var(--admin-text-muted)] uppercase tracking-wider">
            Loading Question Bank items from questionnaire_db...
          </p>
        </div>
      ) : questions.length === 0 ? (
        <div className="p-12 text-center rounded-[6px] border border-[var(--admin-border)] bg-[var(--admin-surface)] shadow-xs space-y-3">
          <p className="font-mono text-sm font-bold uppercase text-[var(--admin-text-primary)]">
            No questions match the current filters.
          </p>
          <p className="text-xs text-[var(--admin-text-secondary)]">
            Try resetting your search query, behavioral domain, or status filter.
          </p>
          {(search || domainFilter || statusFilter || categoryTab !== "ALL") && (
            <button
              type="button"
              onClick={() => {
                setSearch("");
                setDomainFilter("");
                setStatusFilter("");
                setCategoryTab("ALL");
                setPage(0);
              }}
              className="admin-btn-secondary h-8 px-4 text-xs font-bold uppercase rounded-[4px]"
            >
              Reset All Filters
            </button>
          )}
        </div>
      ) : viewMode === "table" ? (
        /* TABLE VIEW (TABULAR LEDGER WITH INTERNAL SCROLL) */
        <div className="rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] shadow-xs overflow-hidden flex flex-col">
          <div className="overflow-x-auto overflow-y-auto max-h-[580px] xl:max-h-[640px] scrollbar-thin">
            <table className="admin-table w-full">
              <thead className="sticky top-0 z-20 bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)]">
                <tr>
                  <th className="w-36">QUESTION ID</th>
                  <th>PREVIEW &amp; OPTIONS ({tableLanguage.toUpperCase()})</th>
                  <th className="w-28">CATEGORY</th>
                  <th className="w-44">DOMAIN</th>
                  <th className="w-28 text-center">LANGUAGES</th>
                  <th className="w-28">STATUS</th>
                  <th className="w-48 text-right">ACTIONS</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                {questions.map((q) => {
                  const previewText =
                    tableLanguage === "hi"
                      ? q.hindiText || q.englishText
                      : tableLanguage === "hi-Latn"
                      ? q.hinglishText || q.englishText
                      : q.englishText;

                  return (
                    <tr key={q.id} className="hover:bg-[var(--admin-surface-hover)] transition-colors">
                      {/* QUESTION ID */}
                      <td className="align-top font-mono p-3">
                        <div className="font-bold text-xs text-[var(--admin-text-primary)]">
                          {q.canonicalQuestionId}
                        </div>
                        {q.canonicalAlias && (
                          <div className="text-[10px] text-[var(--admin-text-muted)] font-mono">
                            alias: {q.canonicalAlias}
                          </div>
                        )}
                        {q.sourcePage && (
                          <div className="text-[10px] text-[var(--admin-text-muted)] font-mono">
                            p. {q.sourcePage}
                          </div>
                        )}
                      </td>

                      {/* PREVIEW & OPTIONS */}
                      <td className="align-top p-3 space-y-2">
                        <p className="text-xs sm:text-[13px] font-bold text-[var(--admin-text-primary)] leading-relaxed">
                          {previewText || "—"}
                        </p>
                        {q.approvedHelpText && (
                          <div className="text-[11px] text-[var(--admin-text-secondary)] italic border-l-2 border-[var(--admin-border-strong)] pl-2 py-0.5">
                            <span className="font-semibold text-[var(--admin-text-primary)]">Guidance: </span>
                            <span>{q.approvedHelpText}</span>
                          </div>
                        )}

                        <div className="flex flex-wrap gap-1.5 pt-1">
                          {(q.options || []).map((opt) => {
                            const optLabel =
                              tableLanguage === "hi"
                                ? opt.hindiLabel || opt.englishLabel
                                : tableLanguage === "hi-Latn"
                                ? opt.hinglishLabel || opt.englishLabel
                                : opt.englishLabel;
                            return (
                              <span
                                key={opt.code}
                                className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border-strong)] font-mono text-[var(--admin-text-primary)] shadow-2xs"
                              >
                                <strong className="text-[var(--admin-text-primary)] font-bold">[{opt.code}]</strong>{" "}
                                <span className="font-medium text-[var(--admin-text-secondary)]">{optLabel}</span>
                              </span>
                            );
                          })}
                        </div>
                      </td>

                      {/* CATEGORY */}
                      <td className="align-top p-3">
                        <span
                          className={`px-2 py-0.5 rounded-[3px] text-[10px] font-mono font-bold tracking-wider uppercase border ${
                            q.category === "ASD"
                              ? "bg-sky-50 text-sky-800 border-sky-300 dark:bg-sky-950 dark:text-sky-300 dark:border-sky-700"
                              : q.category === "ADHD"
                              ? "bg-amber-50 text-amber-800 border-amber-300 dark:bg-amber-950 dark:text-amber-300 dark:border-amber-700"
                              : "bg-zinc-100 text-zinc-800 border-zinc-300 dark:bg-zinc-800 dark:text-zinc-200 dark:border-zinc-600"
                          }`}
                        >
                          {q.category}
                        </span>
                      </td>

                      {/* DOMAIN */}
                      <td className="align-top p-3">
                        <span className="px-2 py-0.5 rounded-[3px] text-[11px] font-mono font-bold bg-[var(--admin-surface-subtle)] border border-[var(--admin-border-strong)] text-[var(--admin-text-primary)] inline-block">
                          {q.primaryDomain || "GENERAL"}
                        </span>
                      </td>

                      {/* LANGUAGES */}
                      <td className="align-top text-center p-3">
                        <div className="inline-flex items-center gap-1">
                          <span
                            className={`px-1.5 py-0.5 rounded text-[10px] font-mono font-bold ${
                              q.englishText ? "bg-emerald-100 text-emerald-800 border border-emerald-300 dark:bg-emerald-950 dark:text-emerald-300" : "bg-zinc-100 text-zinc-400"
                            }`}
                            title="English available"
                          >
                            EN
                          </span>
                          <span
                            className={`px-1.5 py-0.5 rounded text-[10px] font-mono font-bold ${
                              q.hindiText ? "bg-emerald-100 text-emerald-800 border border-emerald-300 dark:bg-emerald-950 dark:text-emerald-300" : "bg-zinc-100 text-zinc-400"
                            }`}
                            title="Hindi Devanagari available"
                          >
                            HI
                          </span>
                          <span
                            className={`px-1.5 py-0.5 rounded text-[10px] font-mono font-bold ${
                              q.hinglishText ? "bg-emerald-100 text-emerald-800 border border-emerald-300 dark:bg-emerald-950 dark:text-emerald-300" : "bg-zinc-100 text-zinc-400"
                            }`}
                            title="Hinglish Roman Hindi available"
                          >
                            HL
                          </span>
                        </div>
                      </td>

                      {/* STATUS */}
                      <td className="align-top p-3">
                        <span
                          className={`admin-badge text-[10px] font-mono font-bold px-2 py-0.5 rounded-[4px] ${
                            q.status === "PUBLISHED"
                              ? "admin-badge-success"
                              : q.status === "ARCHIVED"
                              ? "admin-badge-neutral"
                              : "admin-badge-warning"
                          }`}
                        >
                          &bull; {q.status}
                        </span>
                      </td>

                      {/* ACTIONS */}
                      <td className="align-top text-right whitespace-nowrap p-3">
                        <div className="inline-flex items-center gap-1">
                          <button
                            type="button"
                            onClick={() => {
                              setParentPreviewQuestion(q);
                              setParentPreviewLang("en");
                            }}
                            className="admin-btn-secondary h-7 px-2.5 text-[11px] font-bold uppercase rounded-[3px] text-indigo-700 dark:text-indigo-400"
                            title="Preview as parent in chat simulation"
                          >
                            PREVIEW
                          </button>
                          <button
                            type="button"
                            onClick={() => setViewQuestion(q)}
                            className="admin-btn-secondary h-7 px-2 text-[11px] font-bold uppercase rounded-[3px]"
                            title="View 3-language side-by-side comparison"
                          >
                            VIEW
                          </button>
                          <button
                            type="button"
                            onClick={() => openEditModal(q)}
                            className="admin-btn-secondary h-7 px-2 text-[11px] font-bold uppercase rounded-[3px]"
                            title="Edit translations & options"
                          >
                            EDIT
                          </button>
                          <button
                            type="button"
                            onClick={() => handleToggleArchive(q)}
                            className="admin-btn-secondary h-7 px-2 text-[11px] font-bold uppercase rounded-[3px] text-[var(--admin-text-muted)]"
                            title={q.status === "ARCHIVED" ? "Restore question" : "Archive question"}
                          >
                            {q.status === "ARCHIVED" ? "RESTORE" : "ARCHIVE"}
                          </button>
                          {q.status === "DRAFT" && (
                            <button
                              type="button"
                              onClick={() => handleDeleteQuestion(q)}
                              className="admin-btn-secondary h-7 px-2 text-[11px] font-bold uppercase rounded-[3px] text-red-600 hover:bg-red-50"
                              title="Safe delete draft"
                            >
                              DEL
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          <div className="p-3 border-t border-[var(--admin-border)] bg-[var(--admin-surface)]">
            <AdminPagination
              page={page}
              totalPages={totalPages}
              totalElements={totalQuestions}
              size={pageSize}
              onPageChange={setPage}
            />
          </div>
        </div>
      ) : (
        /* CARDS VIEW (WITH INTERNAL SCROLL) */
        <div className="space-y-4">
          <div className="overflow-y-auto max-h-[580px] xl:max-h-[640px] pr-2 scrollbar-thin">
            <div className="grid grid-cols-1 xl:grid-cols-2 gap-5 sm:gap-6">
              {questions.map((q) => {
                const previewText =
                  tableLanguage === "hi"
                    ? q.hindiText || q.englishText
                    : tableLanguage === "hi-Latn"
                    ? q.hinglishText || q.englishText
                    : q.englishText;

                return (
                  <div
                    key={q.id}
                    className="rounded-[6px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-5 sm:p-6 shadow-xs hover:border-[var(--admin-border-strong)] transition-all flex flex-col justify-between space-y-4"
                  >
                    {/* Card Header */}
                    <div className="flex items-start justify-between gap-3">
                      <div className="flex items-center gap-2 flex-wrap">
                        <span className="px-2.5 py-1 rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border-strong)] font-mono font-bold text-xs text-[var(--admin-text-primary)]">
                          {q.canonicalQuestionId}
                        </span>
                        {q.canonicalAlias && (
                          <span className="text-[11px] font-mono text-[var(--admin-text-muted)] px-2 py-0.5 rounded border border-dashed border-[var(--admin-border)] bg-[var(--admin-surface)]">
                            {q.canonicalAlias}
                          </span>
                        )}
                        <span
                          className={`px-2.5 py-0.5 rounded-[4px] text-[10px] font-mono font-bold tracking-wider uppercase border ${
                            q.category === "ASD"
                              ? "bg-sky-50 text-sky-800 border-sky-300 dark:bg-sky-950 dark:text-sky-300 dark:border-sky-700"
                              : q.category === "ADHD"
                              ? "bg-amber-50 text-amber-800 border-amber-300 dark:bg-amber-950 dark:text-amber-300 dark:border-amber-700"
                              : "bg-zinc-100 text-zinc-800 border-zinc-300 dark:bg-zinc-800 dark:text-zinc-200 dark:border-zinc-600"
                          }`}
                        >
                          {q.category}
                        </span>
                        <span className="px-2.5 py-0.5 rounded-[4px] text-[11px] font-mono font-bold bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] text-[var(--admin-text-primary)]">
                          {q.primaryDomain || "GENERAL"}
                        </span>
                      </div>

                      <div className="flex items-center gap-2 shrink-0">
                        <span
                          className={`admin-badge text-[10px] font-mono font-bold px-2.5 py-0.5 rounded-[4px] ${
                            q.status === "PUBLISHED"
                              ? "admin-badge-success"
                              : q.status === "ARCHIVED"
                              ? "admin-badge-neutral"
                              : "admin-badge-warning"
                          }`}
                        >
                          &bull; {q.status}
                        </span>
                        {q.sourcePage && (
                          <span className="text-[11px] font-mono text-[var(--admin-text-muted)] font-medium">
                            p. {q.sourcePage}
                          </span>
                        )}
                      </div>
                    </div>

                    {/* Card Body: Question Prompt */}
                    <div className="space-y-2">
                      <h3 className="text-sm sm:text-base font-bold text-[var(--admin-text-primary)] leading-snug">
                        {previewText}
                      </h3>
                      {q.approvedHelpText && (
                        <div className="text-xs text-[var(--admin-text-primary)] bg-[var(--admin-surface-subtle)] border-l-2 border-[var(--admin-text-primary)] px-3 py-2 rounded-r-[4px] leading-relaxed">
                          <strong className="font-bold text-[var(--admin-text-primary)]">Guidance: </strong>
                          <span className="text-[var(--admin-text-secondary)]">{q.approvedHelpText}</span>
                        </div>
                      )}
                    </div>

                    {/* Card Response Options */}
                    <div className="space-y-2 pt-1">
                      <span className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)] font-bold tracking-wider">
                        Response Choices ({q.options?.length || 0}):
                      </span>
                      <div className="flex flex-wrap gap-2">
                        {(q.options || []).map((opt) => {
                          const optLabel =
                            tableLanguage === "hi"
                              ? opt.hindiLabel || opt.englishLabel
                              : tableLanguage === "hi-Latn"
                              ? opt.hinglishLabel || opt.englishLabel
                              : opt.englishLabel;
                          return (
                            <span
                              key={opt.code}
                              className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-[4px] text-xs font-mono bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] text-[var(--admin-text-primary)] shadow-2xs"
                            >
                              <strong className="font-bold text-[var(--admin-text-primary)]">[{opt.code}]</strong>{" "}
                              <span className="text-[var(--admin-text-primary)] font-medium">{optLabel}</span>
                            </span>
                          );
                        })}
                      </div>
                    </div>

                    {/* Card Footer: Language Indicators & Action Buttons */}
                    <div className="pt-3.5 border-t border-[var(--admin-border)] flex items-center justify-between gap-3 flex-wrap">
                      <div className="inline-flex items-center gap-1.5">
                        <span
                          className={`px-2 py-0.5 rounded text-[10px] font-mono font-bold uppercase ${
                            q.englishText
                              ? "bg-emerald-100 text-emerald-800 border border-emerald-300 dark:bg-emerald-950 dark:text-emerald-300 dark:border-emerald-700"
                              : "bg-zinc-100 text-zinc-400 border border-zinc-200"
                          }`}
                          title="English available"
                        >
                          EN
                        </span>
                        <span
                          className={`px-2 py-0.5 rounded text-[10px] font-mono font-bold uppercase ${
                            q.hindiText
                              ? "bg-emerald-100 text-emerald-800 border border-emerald-300 dark:bg-emerald-950 dark:text-emerald-300 dark:border-emerald-700"
                              : "bg-zinc-100 text-zinc-400 border border-zinc-200"
                          }`}
                          title="Hindi Devanagari available"
                        >
                          HI
                        </span>
                        <span
                          className={`px-2 py-0.5 rounded text-[10px] font-mono font-bold uppercase ${
                            q.hinglishText
                              ? "bg-emerald-100 text-emerald-800 border border-emerald-300 dark:bg-emerald-950 dark:text-emerald-300 dark:border-emerald-700"
                              : "bg-zinc-100 text-zinc-400 border border-zinc-200"
                          }`}
                          title="Hinglish Roman Hindi available"
                        >
                          HL
                        </span>
                      </div>

                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => {
                            setParentPreviewQuestion(q);
                            setParentPreviewLang("en");
                          }}
                          className="admin-btn-secondary h-[30px] px-3 text-xs font-bold uppercase rounded-[4px] text-indigo-700 dark:text-indigo-400"
                          title="Preview as parent in chat simulation"
                        >
                          PREVIEW
                        </button>
                        <button
                          type="button"
                          onClick={() => setViewQuestion(q)}
                          className="admin-btn-secondary h-[30px] px-3 text-xs font-bold uppercase rounded-[4px]"
                          title="View 3-language side-by-side comparison"
                        >
                          VIEW
                        </button>
                        <button
                          type="button"
                          onClick={() => openEditModal(q)}
                          className="admin-btn-secondary h-[30px] px-3 text-xs font-bold uppercase rounded-[4px]"
                          title="Edit translations & options"
                        >
                          EDIT
                        </button>
                        <button
                          type="button"
                          onClick={() => handleToggleArchive(q)}
                          className="admin-btn-secondary h-[30px] px-2.5 text-xs font-bold uppercase rounded-[4px] text-[var(--admin-text-muted)]"
                          title={q.status === "ARCHIVED" ? "Restore question" : "Archive question"}
                        >
                          {q.status === "ARCHIVED" ? "RESTORE" : "ARCHIVE"}
                        </button>
                        {q.status === "DRAFT" && (
                          <button
                            type="button"
                            onClick={() => handleDeleteQuestion(q)}
                            className="admin-btn-secondary h-[30px] px-2.5 text-xs font-bold uppercase rounded-[4px] text-red-600 hover:bg-red-50"
                            title="Safe delete draft"
                          >
                            DEL
                          </button>
                        )}
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          <AdminPagination
            page={page}
            totalPages={totalPages}
            totalElements={totalQuestions}
            size={pageSize}
            onPageChange={setPage}
          />
        </div>
      )}

      {/* QUESTIONNAIRE INSTRUMENTS SUMMARY (CONTAINERS) */}
      {questionnaires.length > 0 && (
        <section className="mt-10 pt-6 border-t border-[var(--admin-border)]">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h2 className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-secondary)]">
                Registered Screening Instruments (Container Specifications)
              </h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Top-level instrument containers deployed to active clinical workflows.
              </p>
            </div>
          </div>
          <div className="admin-table-container">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>INSTRUMENT CODE</th>
                  <th>NAME</th>
                  <th>CATEGORY</th>
                  <th>AGE RANGE</th>
                  <th>LATEST VERSION</th>
                  <th>STATUS</th>
                  <th className="text-right">ACTION</th>
                </tr>
              </thead>
              <tbody>
                {questionnaires.map((inst) => (
                  <tr key={inst.id}>
                    <td className="font-mono font-bold text-xs">{inst.code}</td>
                    <td className="text-xs font-medium">{inst.name}</td>
                    <td>
                      <span className="admin-badge admin-badge-neutral">{inst.category}</span>
                    </td>
                    <td className="font-mono text-xs text-[var(--admin-text-secondary)]">
                      {inst.minimumAgeMonths != null && inst.maximumAgeMonths != null
                        ? `${Math.floor(inst.minimumAgeMonths / 12)}y – ${Math.floor(inst.maximumAgeMonths / 12)}y (${inst.minimumAgeMonths}–${inst.maximumAgeMonths}m)`
                        : "Any age"}
                    </td>
                    <td className="font-mono text-xs">v{inst.latestVersion}</td>
                    <td>
                      <span className="admin-badge admin-badge-success">
                        {inst.latestVersionStatus || "PUBLISHED"}
                      </span>
                    </td>
                    <td className="text-right">
                      <Link
                        href={`/admin/questionnaires/${encodeURIComponent(inst.id)}`}
                        className="admin-btn-secondary h-7 px-3 text-[11px] font-bold uppercase rounded-[3px] inline-flex items-center"
                      >
                        MANAGE &rarr;
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* ============================================================== */}
      {/* VIEW DETAIL DRAWER (SIDE-BY-SIDE TRILINGUAL COMPARISON) */}
      {/* ============================================================== */}
      {viewQuestion && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 sm:p-6 backdrop-blur-xs">
          <div className="relative w-full max-w-4xl max-h-[90vh] overflow-y-auto rounded-[6px] bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] p-6 shadow-xl space-y-6">
            <div className="flex items-start justify-between border-b border-[var(--admin-border)] pb-4">
              <div>
                <div className="flex items-center gap-2">
                  <span className="font-mono text-xs font-bold uppercase text-[var(--admin-text-muted)]">
                    QUESTION DETAIL &bull; PROVENANCE
                  </span>
                  <span className="admin-badge admin-badge-info">{viewQuestion.category}</span>
                  <span className="admin-badge admin-badge-success">{viewQuestion.status}</span>
                </div>
                <h2 className="mt-1 text-lg font-bold text-[var(--admin-text-primary)]">
                  {viewQuestion.canonicalQuestionId}{" "}
                  {viewQuestion.canonicalAlias ? `(${viewQuestion.canonicalAlias})` : ""}
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setViewQuestion(null)}
                className="p-1 rounded text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            {/* METADATA BAR */}
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 p-3 rounded bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] text-xs font-mono">
              <div>
                <span className="text-[var(--admin-text-muted)] block text-[10px] uppercase">Domain</span>
                <strong className="text-[var(--admin-text-primary)]">{viewQuestion.primaryDomain || "GENERAL"}</strong>
              </div>
              <div>
                <span className="text-[var(--admin-text-muted)] block text-[10px] uppercase">Source Document</span>
                <strong className="text-[var(--admin-text-primary)]">{viewQuestion.sourceDocument || "CASST Battery"}</strong>
              </div>
              <div>
                <span className="text-[var(--admin-text-muted)] block text-[10px] uppercase">Source Page</span>
                <strong className="text-[var(--admin-text-primary)]">Page {viewQuestion.sourcePage || "1"}</strong>
              </div>
              <div>
                <span className="text-[var(--admin-text-muted)] block text-[10px] uppercase">Last Updated</span>
                <strong className="text-[var(--admin-text-primary)]">{formatDate(viewQuestion.updatedAt)}</strong>
              </div>
            </div>

            {/* 3-COLUMN TRILINGUAL SIDE-BY-SIDE COMPARISON */}
            <div>
              <h3 className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)] mb-2">
                Trilingual Question Text Adaptations
              </h3>
              <div className="grid grid-cols-1 md:grid-cols-3 gap-3.5">
                {/* ENGLISH */}
                <div className="p-4 rounded border border-[var(--admin-border)] bg-[var(--admin-surface)] space-y-2">
                  <div className="flex items-center justify-between">
                    <span className="font-mono text-[11px] font-bold uppercase text-[var(--admin-text-muted)]">
                      ENGLISH (SOURCE)
                    </span>
                    <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-emerald-50 text-emerald-700">en</span>
                  </div>
                  <p className="text-xs text-[var(--admin-text-primary)] font-medium leading-relaxed">
                    {viewQuestion.englishText || "—"}
                  </p>
                  {viewQuestion.approvedHelpText && (
                    <div className="pt-2 border-t border-[var(--admin-border)] text-[11px] text-[var(--admin-text-secondary)] italic">
                      Help: {viewQuestion.approvedHelpText}
                    </div>
                  )}
                </div>

                {/* HINDI */}
                <div className="p-4 rounded border border-[var(--admin-border)] bg-[var(--admin-surface)] space-y-2">
                  <div className="flex items-center justify-between">
                    <span className="font-mono text-[11px] font-bold uppercase text-[var(--admin-text-muted)]">
                      हिन्दी (DEVANAGARI)
                    </span>
                    <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-emerald-50 text-emerald-700">hi</span>
                  </div>
                  <p className="text-xs text-[var(--admin-text-primary)] font-medium leading-relaxed font-sans">
                    {viewQuestion.hindiText || "—"}
                  </p>
                </div>

                {/* HINGLISH */}
                <div className="p-4 rounded border border-[var(--admin-border)] bg-[var(--admin-surface)] space-y-2">
                  <div className="flex items-center justify-between">
                    <span className="font-mono text-[11px] font-bold uppercase text-[var(--admin-text-muted)]">
                      HINGLISH (ROMAN HINDI)
                    </span>
                    <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-emerald-50 text-emerald-700">hi-Latn</span>
                  </div>
                  <p className="text-xs text-[var(--admin-text-primary)] font-medium leading-relaxed">
                    {viewQuestion.hinglishText || "—"}
                  </p>
                </div>
              </div>
            </div>

            {/* CANONICAL OPTIONS TABLE */}
            <div>
              <h3 className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)] mb-2">
                Canonical Response Options Library ({viewQuestion.options?.length || 0} Options)
              </h3>
              <div className="admin-table-container">
                <table className="admin-table text-xs">
                  <thead>
                    <tr>
                      <th className="w-16">ORDER</th>
                      <th className="w-36">CANONICAL CODE</th>
                      <th>ENGLISH LABEL</th>
                      <th>HINDI LABEL (DEVANAGARI)</th>
                      <th>HINGLISH LABEL</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(viewQuestion.options || []).map((opt) => (
                      <tr key={opt.code}>
                        <td className="font-mono text-center">{opt.order}</td>
                        <td className="font-mono font-bold">{opt.code}</td>
                        <td>{opt.englishLabel}</td>
                        <td className="font-sans">{opt.hindiLabel || "—"}</td>
                        <td>{opt.hinglishLabel || "—"}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            {/* AUDIT / FOOTER */}
            <div className="flex items-center justify-between pt-3 border-t border-[var(--admin-border)] text-xs font-mono text-[var(--admin-text-muted)]">
              <span>Provenance: CLINICAL_TRANSLATION &bull; Immutable in published assessments</span>
              <button
                type="button"
                onClick={() => setViewQuestion(null)}
                className="admin-btn-secondary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ============================================================== */}
      {/* PARENT PREVIEW SIMULATION MODAL */}
      {/* ============================================================== */}
      {parentPreviewQuestion && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 sm:p-6 backdrop-blur-xs">
          <div className="relative w-full max-w-xl rounded-[8px] bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] p-6 shadow-2xl space-y-4">
            <div className="flex items-center justify-between border-b border-[var(--admin-border)] pb-3">
              <div className="flex items-center gap-2">
                <span className="w-2.5 h-2.5 rounded-full bg-emerald-500 animate-pulse" />
                <span className="font-mono text-xs font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  CAREGIVER CHATBOT PREVIEW (READ ONLY)
                </span>
              </div>
              <button
                type="button"
                onClick={() => setParentPreviewQuestion(null)}
                className="p-1 rounded text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            {/* PREVIEW LANGUAGE SWITCHER */}
            <div className="flex items-center justify-between p-2.5 rounded bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)]">
              <span className="text-xs font-mono text-[var(--admin-text-secondary)]">
                Viewing language:
              </span>
              <div className="inline-flex gap-1">
                {[
                  { code: "en", label: "English" },
                  { code: "hi", label: "हिन्दी" },
                  { code: "hi-Latn", label: "Hinglish" },
                ].map((l) => (
                  <button
                    key={l.code}
                    type="button"
                    onClick={() => setParentPreviewLang(l.code as "en" | "hi" | "hi-Latn")}
                    className={`px-3 py-1 rounded text-xs font-bold transition-colors ${
                      parentPreviewLang === l.code
                        ? "bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] text-[var(--admin-text-primary)] shadow-xs"
                        : "text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
                    }`}
                  >
                    {l.label}
                  </button>
                ))}
              </div>
            </div>

            {/* QUESTION CARD REPLICA */}
            <div className="rounded-[6px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-5 shadow-sm space-y-4">
              <div className="flex items-center justify-between text-[11px] font-mono text-[var(--admin-text-muted)]">
                <span>QUESTION {parentPreviewQuestion.canonicalQuestionId}</span>
                <span>{parentPreviewQuestion.category} SCREENING</span>
              </div>

              <h3 className="text-base font-bold text-[var(--admin-text-primary)] leading-snug">
                {parentPreviewLang === "hi"
                  ? parentPreviewQuestion.hindiText || parentPreviewQuestion.englishText
                  : parentPreviewLang === "hi-Latn"
                  ? parentPreviewQuestion.hinglishText || parentPreviewQuestion.englishText
                  : parentPreviewQuestion.englishText}
              </h3>

              {/* LIVE AUDIO PREVIEW BUTTON */}
              <div>
                <button
                  type="button"
                  className="h-8 px-3 rounded text-xs font-bold uppercase border border-[var(--admin-border)] inline-flex items-center gap-1.5 text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                  onClick={() => {
                    const text =
                      parentPreviewLang === "hi"
                        ? parentPreviewQuestion.hindiText || parentPreviewQuestion.englishText
                        : parentPreviewLang === "hi-Latn"
                        ? parentPreviewQuestion.hinglishText || parentPreviewQuestion.englishText
                        : parentPreviewQuestion.englishText;
                    if (typeof window !== "undefined" && "speechSynthesis" in window && text) {
                      window.speechSynthesis.cancel();
                      const utter = new SpeechSynthesisUtterance(text);
                      utter.lang = parentPreviewLang === "hi" ? "hi-IN" : "en-IN";
                      utter.rate = 0.95;
                      window.speechSynthesis.speak(utter);
                    }
                  }}
                >
                  🔊 Listen to question
                </button>
              </div>

              {/* RESPONSE OPTIONS RADIO GROUP */}
              <div className="space-y-2 pt-2">
                <p className="text-[11px] font-mono uppercase text-[var(--admin-text-muted)] font-bold">
                  Select one answer:
                </p>
                {(parentPreviewQuestion.options || []).map((opt) => {
                  const label =
                    parentPreviewLang === "hi"
                      ? opt.hindiLabel || opt.englishLabel
                      : parentPreviewLang === "hi-Latn"
                      ? opt.hinglishLabel || opt.englishLabel
                      : opt.englishLabel;
                  return (
                    <label
                      key={opt.code}
                      className="flex items-center gap-3 p-3 rounded-[4px] border border-[var(--admin-border)] hover:bg-[var(--admin-surface-subtle)] cursor-pointer text-xs font-medium text-[var(--admin-text-primary)]"
                    >
                      <input type="radio" name="preview_choice" className="size-4" />
                      <span>{label}</span>
                    </label>
                  );
                })}
              </div>

              <div className="pt-2">
                <button
                  type="button"
                  disabled
                  className="admin-btn-primary w-full h-[38px] text-xs font-bold uppercase rounded-[4px] opacity-75 cursor-not-allowed"
                >
                  Submit Answer (Preview Only)
                </button>
              </div>
            </div>

            <p className="text-center text-[11px] font-mono text-[var(--admin-text-muted)]">
              This preview matches the interactive Caregiver Chat experience. Confirmed answers are not saved to the database.
            </p>
          </div>
        </div>
      )}

      {/* ============================================================== */}
      {/* EDIT QUESTION MODAL */}
      {/* ============================================================== */}
      {editQuestion && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 sm:p-6 backdrop-blur-xs">
          <div className="relative w-full max-w-2xl max-h-[90vh] overflow-y-auto rounded-[6px] bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] p-6 shadow-xl space-y-4">
            <div className="flex items-center justify-between border-b border-[var(--admin-border)] pb-3">
              <div>
                <span className="font-mono text-xs font-bold uppercase text-[var(--admin-text-muted)]">
                  EDIT QUESTION // {editQuestion.category}
                </span>
                <h2 className="text-base font-bold text-[var(--admin-text-primary)]">
                  {editQuestion.canonicalQuestionId}
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setEditQuestion(null)}
                className="p-1 rounded text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="admin-label">Behavioral Domain</label>
                <AdminSelect
                  value={editDomain}
                  onChange={setEditDomain}
                  options={DOMAIN_OPTIONS.filter((d) => d.value !== "")}
                />
              </div>
              <div>
                <label className="admin-label">Source Document Page</label>
                <input
                  type="text"
                  value={editSourcePage}
                  onChange={(e) => setEditSourcePage(e.target.value)}
                  className="admin-input h-[34px] text-xs"
                  placeholder="e.g. 12"
                />
              </div>
            </div>

            {/* LANGUAGE TABS */}
            <div>
              <div className="flex items-center gap-2 border-b border-[var(--admin-border)] pb-2 mb-3">
                {[
                  { code: "en", label: "English (Required)" },
                  { code: "hi", label: "हिन्दी (Devanagari)" },
                  { code: "hi-Latn", label: "Hinglish (Roman Hindi)" },
                ].map((t) => (
                  <button
                    key={t.code}
                    type="button"
                    onClick={() => setEditLangTab(t.code as "en" | "hi" | "hi-Latn")}
                    className={`px-3 py-1 text-xs font-bold rounded-[3px] transition-colors ${
                      editLangTab === t.code
                        ? "bg-[var(--admin-surface-subtle)] text-[var(--admin-text-primary)] font-extrabold border border-[var(--admin-border)]"
                        : "text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                    }`}
                  >
                    {t.label}
                  </button>
                ))}
              </div>

              {editLangTab === "en" && (
                <div className="space-y-3">
                  <div>
                    <label className="admin-label">English Question Text *</label>
                    <textarea
                      rows={3}
                      value={editEnglishText}
                      onChange={(e) => setEditEnglishText(e.target.value)}
                      className="admin-input text-xs w-full p-2.5 font-sans"
                      required
                    />
                  </div>
                  <div>
                    <label className="admin-label">Approved Clinical Guidance / Help Text</label>
                    <input
                      type="text"
                      value={editEnglishHelp}
                      onChange={(e) => setEditEnglishHelp(e.target.value)}
                      className="admin-input h-[34px] text-xs w-full"
                      placeholder="Optional explanation for caregiver"
                    />
                  </div>
                </div>
              )}

              {editLangTab === "hi" && (
                <div className="space-y-3">
                  <div>
                    <label className="admin-label">Hindi Question Text (देवनागरी)</label>
                    <textarea
                      rows={3}
                      value={editHindiText}
                      onChange={(e) => setEditHindiText(e.target.value)}
                      className="admin-input text-xs w-full p-2.5 font-sans"
                      placeholder="उदा: क्या आपका बच्चा आवाज़ देने पर पलटता है?"
                    />
                  </div>
                </div>
              )}

              {editLangTab === "hi-Latn" && (
                <div className="space-y-3">
                  <div>
                    <label className="admin-label">Hinglish Question Text (Roman Hindi)</label>
                    <textarea
                      rows={3}
                      value={editHinglishText}
                      onChange={(e) => setEditHinglishText(e.target.value)}
                      className="admin-input text-xs w-full p-2.5"
                      placeholder="e.g. Kya aapka bachha aawaz dene par dekhta hai?"
                    />
                  </div>
                </div>
              )}
            </div>

            <div className="flex items-center justify-end gap-2.5 pt-4 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setEditQuestion(null)}
                className="admin-btn-secondary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={savingEdit}
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => handleSaveEdit(false)}
                className="admin-btn-secondary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={savingEdit}
              >
                {savingEdit ? "Saving…" : "Save Changes"}
              </button>
              <button
                type="button"
                onClick={() => handleSaveEdit(true)}
                className="admin-btn-primary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={savingEdit}
              >
                {savingEdit ? "Publishing…" : "Keep & Publish"}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ============================================================== */}
      {/* ADD QUESTION MODAL */}
      {/* ============================================================== */}
      {showAddQuestionModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 sm:p-6 backdrop-blur-xs">
          <form
            onSubmit={handleAddQuestion}
            className="relative w-full max-w-2xl max-h-[90vh] overflow-y-auto rounded-[6px] bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] p-6 shadow-xl space-y-4"
          >
            <div className="flex items-center justify-between border-b border-[var(--admin-border)] pb-3">
              <div>
                <span className="font-mono text-xs font-bold uppercase text-[var(--admin-text-muted)]">
                  QUESTION BANK // NEW ITEM
                </span>
                <h2 className="text-base font-bold text-[var(--admin-text-primary)]">
                  Add Screening Question
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setShowAddQuestionModal(false)}
                className="p-1 rounded text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <div>
                <label className="admin-label">Category *</label>
                <select
                  value={newCategory}
                  onChange={(e) => setNewCategory(e.target.value as "ASD" | "ADHD" | "COMBINED")}
                  className="admin-input h-[34px] text-xs w-full"
                >
                  <option value="ASD">ASD (Autism)</option>
                  <option value="ADHD">ADHD Evaluation</option>
                  <option value="COMBINED">COMMON / Combined</option>
                </select>
              </div>
              <div>
                <label className="admin-label">Question ID (Optional)</label>
                <input
                  type="text"
                  value={newQuestionId}
                  onChange={(e) => setNewQuestionId(e.target.value.toUpperCase())}
                  className="admin-input h-[34px] text-xs w-full font-mono"
                  placeholder="Auto if blank"
                />
              </div>
              <div>
                <label className="admin-label">Source Document Page</label>
                <input
                  type="text"
                  value={newSourcePage}
                  onChange={(e) => setNewSourcePage(e.target.value)}
                  className="admin-input h-[34px] text-xs w-full"
                  placeholder="e.g. 14"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="admin-label">Behavioral Domain *</label>
                <AdminSelect
                  value={newDomain}
                  onChange={setNewDomain}
                  options={DOMAIN_OPTIONS.filter((d) => d.value !== "")}
                />
              </div>
              <div>
                <label className="admin-label">Canonical Response Option Preset *</label>
                <select
                  value={newOptionPreset}
                  onChange={(e) => setNewOptionPreset(e.target.value)}
                  className="admin-input h-[34px] text-xs w-full"
                >
                  {Object.entries(CANONICAL_OPTION_SETS).map(([k, v]) => (
                    <option key={k} value={k}>
                      {k} &mdash; {v.label}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {/* TRILINGUAL INPUT TABS */}
            <div>
              <div className="flex items-center gap-2 border-b border-[var(--admin-border)] pb-2 mb-3">
                {[
                  { code: "en", label: "English (Required)" },
                  { code: "hi", label: "हिन्दी (Devanagari)" },
                  { code: "hi-Latn", label: "Hinglish (Roman Hindi)" },
                ].map((t) => (
                  <button
                    key={t.code}
                    type="button"
                    onClick={() => setAddLangTab(t.code as "en" | "hi" | "hi-Latn")}
                    className={`px-3 py-1 text-xs font-bold rounded-[3px] transition-colors ${
                      addLangTab === t.code
                        ? "bg-[var(--admin-surface-subtle)] text-[var(--admin-text-primary)] font-extrabold border border-[var(--admin-border)]"
                        : "text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                    }`}
                  >
                    {t.label}
                  </button>
                ))}
              </div>

              {addLangTab === "en" && (
                <div className="space-y-3">
                  <div>
                    <label className="admin-label">English Question Prompt *</label>
                    <textarea
                      rows={3}
                      value={newEnglishText}
                      onChange={(e) => setNewEnglishText(e.target.value)}
                      className="admin-input text-xs w-full p-2.5 font-sans"
                      placeholder="Does your child look at you when you call their name?"
                      required
                    />
                  </div>
                  <div>
                    <label className="admin-label">Clinical Guidance / Help Text</label>
                    <input
                      type="text"
                      value={newEnglishHelp}
                      onChange={(e) => setNewEnglishHelp(e.target.value)}
                      className="admin-input h-[34px] text-xs w-full"
                      placeholder="Optional explanation for caregiver"
                    />
                  </div>
                </div>
              )}

              {addLangTab === "hi" && (
                <div className="space-y-3">
                  <div>
                    <label className="admin-label">Hindi Question Text (देवनागरी)</label>
                    <textarea
                      rows={3}
                      value={newHindiText}
                      onChange={(e) => setNewHindiText(e.target.value)}
                      className="admin-input text-xs w-full p-2.5 font-sans"
                      placeholder="क्या आपका बच्चा नाम पुकारने पर आपकी ओर देखता है?"
                    />
                  </div>
                </div>
              )}

              {addLangTab === "hi-Latn" && (
                <div className="space-y-3">
                  <div>
                    <label className="admin-label">Hinglish Question Text (Roman Hindi)</label>
                    <textarea
                      rows={3}
                      value={newHinglishText}
                      onChange={(e) => setNewHinglishText(e.target.value)}
                      className="admin-input text-xs w-full p-2.5"
                      placeholder="Kya aapka bachha naam pukaarne par aapki taraf dekhta hai?"
                    />
                  </div>
                </div>
              )}
            </div>

            <div className="flex items-center justify-end gap-2.5 pt-4 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setShowAddQuestionModal(false)}
                className="admin-btn-secondary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={addingQuestion}
              >
                Cancel
              </button>
              <button
                type="submit"
                className="admin-btn-primary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={addingQuestion}
              >
                {addingQuestion ? "Creating…" : "Create Draft Question"}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* ============================================================== */}
      {/* EXPORT PDF MODAL */}
      {/* ============================================================== */}
      {showExportModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 sm:p-6 backdrop-blur-xs">
          <div className="relative w-full max-w-md rounded-[6px] bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] p-6 shadow-xl space-y-4">
            <div className="flex items-center justify-between border-b border-[var(--admin-border)] pb-3">
              <div>
                <span className="font-mono text-xs font-bold uppercase text-[var(--admin-text-muted)]">
                  PDF EXPORT TOOL
                </span>
                <h2 className="text-base font-bold text-[var(--admin-text-primary)]">
                  Export Questionnaire Bank
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setShowExportModal(false)}
                className="p-1 rounded text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            <div className="space-y-3">
              <div>
                <label className="admin-label">Category Scope</label>
                <select
                  value={exportCategory}
                  onChange={(e) => setExportCategory(e.target.value)}
                  className="admin-input h-[34px] text-xs w-full"
                >
                  <option value="ALL">All Categories (323 items)</option>
                  <option value="ASD">Autism Spectrum (ASD - 155 items)</option>
                  <option value="ADHD">ADHD Evaluation (108 items)</option>
                  <option value="COMBINED">Common / Combined (60 items)</option>
                </select>
              </div>

              <div>
                <label className="admin-label">Language Output</label>
                <select
                  value={exportLang}
                  onChange={(e) => setExportLang(e.target.value)}
                  className="admin-input h-[34px] text-xs w-full"
                >
                  <option value="ALL">Trilingual (English + Hindi + Hinglish)</option>
                  <option value="en">English Only</option>
                  <option value="hi">हिन्दी (Devanagari) Only</option>
                  <option value="hi-Latn">Hinglish (Roman Hindi) Only</option>
                </select>
              </div>

              <div>
                <label className="admin-label">Status Filter</label>
                <select
                  value={exportStatus}
                  onChange={(e) => setExportStatus(e.target.value)}
                  className="admin-input h-[34px] text-xs w-full"
                >
                  <option value="ALL">All Statuses (Published &amp; Draft)</option>
                  <option value="PUBLISHED">Published Only</option>
                  <option value="ARCHIVED">Archived Only</option>
                </select>
              </div>
            </div>

            <div className="p-3 rounded bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] text-xs text-[var(--admin-text-secondary)]">
              PDF includes institutional header, non-diagnostic clinical audit notice, response option keys, and clean Devanagari Hindi font rendering.
            </div>

            <div className="flex items-center justify-end gap-2.5 pt-3 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setShowExportModal(false)}
                className="admin-btn-secondary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={exporting}
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleExportPdf}
                className="admin-btn-primary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={exporting}
              >
                {exporting ? "Generating…" : "Generate & Print PDF"}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ============================================================== */}
      {/* LEGACY CREATE QUESTIONNAIRE MODAL (BACKWARD COMPATIBILITY) */}
      {/* ============================================================== */}
      {showCreateModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 sm:p-6 backdrop-blur-xs">
          <form
            onSubmit={handleCreateQuestionnaire}
            className="relative w-full max-w-lg rounded-[6px] bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] p-6 shadow-xl space-y-4"
          >
            <div className="flex items-center justify-between border-b border-[var(--admin-border)] pb-3">
              <div>
                <span className="font-mono text-xs font-bold uppercase text-[var(--admin-text-muted)]">
                  NEW SCREENING INSTRUMENT
                </span>
                <h2 className="text-base font-bold text-[var(--admin-text-primary)]">
                  New Screening Instrument
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setShowCreateModal(false)}
                className="p-1 rounded text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            {createError && <AdminAlert type="error" message={createError} />}

            <div className="space-y-3">
              <div>
                <label htmlFor="inst_code" className="admin-label">INSTRUMENT CODE *</label>
                <input
                  id="inst_code"
                  type="text"
                  value={code}
                  onChange={(e) => setCode(e.target.value.toUpperCase())}
                  placeholder="e.g. M-CHAT-R"
                  className="admin-input h-[34px] text-xs w-full font-mono"
                  required
                />
              </div>

              <div>
                <label htmlFor="inst_name" className="admin-label">INSTRUMENT NAME *</label>
                <input
                  id="inst_name"
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="e.g. Modified Checklist for Autism in Toddlers"
                  className="admin-input h-[34px] text-xs w-full"
                  required
                />
              </div>

              <div>
                <label className="admin-label">CATEGORY *</label>
                <select
                  value={category}
                  onChange={(e) => setCategory(e.target.value as "ASD" | "ADHD" | "COMBINED")}
                  className="admin-input h-[34px] text-xs w-full"
                >
                  <option value="ASD">Autism Spectrum Disorder (ASD)</option>
                  <option value="ADHD">ADHD Evaluation</option>
                  <option value="COMBINED">Combined Screening</option>
                </select>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="admin-label">MIN AGE (MONTHS)</label>
                  <input
                    type="number"
                    value={minAge}
                    onChange={(e) => setMinAge(Number(e.target.value))}
                    className="admin-input h-[34px] text-xs w-full font-mono"
                  />
                </div>
                <div>
                  <label className="admin-label">MAX AGE (MONTHS)</label>
                  <input
                    type="number"
                    value={maxAge}
                    onChange={(e) => setMaxAge(Number(e.target.value))}
                    className="admin-input h-[34px] text-xs w-full font-mono"
                  />
                </div>
              </div>

              <div>
                <label className="admin-label">DESCRIPTION</label>
                <textarea
                  rows={2}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  className="admin-input text-xs w-full p-2"
                  placeholder="Clinical purpose and eligibility notes"
                />
              </div>
            </div>

            <div className="flex items-center justify-end gap-2.5 pt-3 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setShowCreateModal(false)}
                className="admin-btn-secondary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={creating}
              >
                Cancel
              </button>
              <button
                type="submit"
                className="admin-btn-primary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px]"
                disabled={creating}
              >
                {creating ? "Creating…" : "+ CREATE QUESTIONNAIRE"}
              </button>
            </div>
          </form>
        </div>
      )}

      {pendingQuestionAction && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
        >
          <div className="admin-card w-full max-w-md space-y-4 p-5 border border-[var(--admin-border-strong)]">
            <div className="space-y-1">
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                {pendingQuestionAction.type === "ARCHIVE"
                  ? `Archive Question ${pendingQuestionAction.question.canonicalQuestionId}?`
                  : `Delete Draft ${pendingQuestionAction.question.canonicalQuestionId}?`}
              </h3>
              <p className="text-xs text-[var(--admin-text-secondary)]">
                {pendingQuestionAction.type === "ARCHIVE"
                  ? "This question will be hidden from active screening until restored."
                  : "This permanently removes the draft question and cannot be undone."}
              </p>
            </div>
            <div className="flex items-center justify-end gap-2 pt-3 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setPendingQuestionAction(null)}
                className="admin-btn-secondary h-9 px-4 text-xs font-semibold"
              >
                CANCEL
              </button>
              <button
                type="button"
                onClick={executePendingQuestionAction}
                className="admin-btn-primary h-9 px-4 text-xs font-bold"
              >
                {pendingQuestionAction.type === "ARCHIVE" ? "CONFIRM ARCHIVE" : "CONFIRM DELETE"}
              </button>
            </div>
          </div>
        </div>
      )}
      </div>
    </div>
  );
}
