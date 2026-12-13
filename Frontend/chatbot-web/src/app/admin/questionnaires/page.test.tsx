import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminQuestionnairesPage from "./page";
import { questionnaireApi } from "@/lib/api/questionnaire-client";

vi.mock("@/lib/api/questionnaire-client", () => ({
  questionnaireApi: {
    adminListQuestionnaires: vi.fn(),
    adminCreateQuestionnaire: vi.fn(),
    adminListQuestionBank: vi.fn(),
    adminGetQuestionBankMetrics: vi.fn(),
    adminCreateQuestionBankItem: vi.fn(),
    adminUpdateQuestionBankItem: vi.fn(),
    adminArchiveQuestionBankItem: vi.fn(),
    adminRestoreQuestionBankItem: vi.fn(),
    adminDeleteQuestionBankItem: vi.fn(),
    adminPublishQuestionBankItem: vi.fn(),
    adminExportQuestionBankItems: vi.fn(),
  },
}));

const mockQuestions = [
  {
    id: "q-uuid-1",
    canonicalQuestionId: "ASD-001",
    canonicalAlias: "ASD-P-001",
    category: "ASD",
    primaryDomain: "SOCIAL_COMMUNICATION",
    sourcePage: "1",
    sourceDocument: "CASST Battery",
    displayOrder: 1,
    previewText: "When your child was young, did they smile when seeing familiar people?",
    englishText: "When your child was young, did they smile when seeing familiar people?",
    hindiText: "जब आपका बच्चा छोटा था, क्या वह जाने-पहचाने लोगों को देखकर मुस्कुराता था?",
    hinglishText: "Jab aapka bachha chhota tha, kya wo jaani-pehchaani shaklon ko dekh kar muskurata tha?",
    approvedHelpText: "Observe spontaneous social smiling.",
    optionsCount: 4,
    options: [
      { code: "YES", englishLabel: "Yes", hindiLabel: "हाँ", hinglishLabel: "Haan", order: 1 },
      { code: "NO", englishLabel: "No", hindiLabel: "नहीं", hinglishLabel: "Nahi", order: 2 },
      { code: "CANNOT_REMEMBER", englishLabel: "Cannot Remember", hindiLabel: "याद नहीं", hinglishLabel: "Yaad nahi", order: 3 },
      { code: "UNSURE", englishLabel: "Unsure", hindiLabel: "पक्का नहीं पता", hinglishLabel: "Pakka nahi pata", order: 4 },
    ],
    status: "PUBLISHED",
    clinicalReviewStatus: "APPROVED",
    updatedAt: "2026-11-22T10:00:00Z",
  },
  {
    id: "q-uuid-2",
    canonicalQuestionId: "ADHD-001",
    canonicalAlias: "ADHD-P-001",
    category: "ADHD",
    primaryDomain: "ATTENTION_CONCENTRATION",
    sourcePage: "1",
    sourceDocument: "CASST Battery",
    displayOrder: 1,
    previewText: "Did symptoms of inattention or hyperactivity appear before age 12?",
    englishText: "Did symptoms of inattention or hyperactivity appear before age 12?",
    hindiText: "क्या ध्यान देने में कठिनाई या अत्यधिक चंचलता 12 वर्ष की आयु से पहले दिखाई दी थी?",
    hinglishText: "Kya attention dene me dikkat ya hyperactivity 12 saal ki umar se pehle dikhayi di thi?",
    approvedHelpText: "Early onset criterion.",
    optionsCount: 4,
    options: [
      { code: "YES", englishLabel: "Yes", hindiLabel: "हाँ", hinglishLabel: "Haan", order: 1 },
      { code: "NO", englishLabel: "No", hindiLabel: "नहीं", hinglishLabel: "Nahi", order: 2 },
    ],
    status: "PUBLISHED",
    clinicalReviewStatus: "APPROVED",
    updatedAt: "2026-11-22T10:00:00Z",
  },
];

describe("AdminQuestionnairesPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI summary cards, and questionnaires table", async () => {
    vi.mocked(questionnaireApi.adminListQuestionnaires).mockResolvedValueOnce([
      {
        id: "q-1",
        code: "M-CHAT-R",
        name: "Modified Checklist for Autism in Toddlers",
        category: "ASD",
        respondentType: "CAREGIVER",
        minimumAgeMonths: 18,
        maximumAgeMonths: 48,
        latestVersion: 1,
        publishedVersion: 1,
        latestVersionStatus: "PUBLISHED",
        updatedAt: "2026-11-20T10:00:00Z",
      },
      {
        id: "q-2",
        code: "ADHD-RS-IV",
        name: "ADHD Rating Scale IV",
        category: "ADHD",
        respondentType: "CAREGIVER",
        minimumAgeMonths: 48,
        maximumAgeMonths: 144,
        latestVersion: 2,
        publishedVersion: 1,
        latestVersionStatus: "DRAFT",
        updatedAt: "2026-11-21T10:00:00Z",
      },
    ]);
    vi.mocked(questionnaireApi.adminListQuestionBank).mockResolvedValueOnce({
      content: mockQuestions,
      totalElements: 323,
      totalPages: 13,
      page: 0,
      size: 25,
      metrics: {
        totalQuestions: 323,
        asdQuestions: 155,
        adhdQuestions: 108,
        commonQuestions: 60,
        publishedQuestions: 323,
        archivedQuestions: 0,
      },
    });

    render(<AdminQuestionnairesPage />);

    expect(screen.getByRole("heading", { name: "QUESTION / BANK" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL OPERATIONS // SCREENING INSTRUMENTS")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL INSTRUMENTS")).toBeInTheDocument();
      expect(screen.getByText("AUTISM SPECTRUM (ASD)")).toBeInTheDocument();
      expect(screen.getByText("ADHD EVALUATION")).toBeInTheDocument();
      expect(screen.getByText("PUBLISHED IN PRODUCTION")).toBeInTheDocument();
    });

    expect(screen.getByText("M-CHAT-R")).toBeInTheDocument();
    expect(screen.getByText("ADHD-RS-IV")).toBeInTheDocument();
    expect(screen.getByText("ASD-001")).toBeInTheDocument();
    expect(screen.getByText("ADHD-001")).toBeInTheDocument();
  });

  it("opens create questionnaire modal on button click", async () => {
    const user = userEvent.setup();
    vi.mocked(questionnaireApi.adminListQuestionnaires).mockResolvedValueOnce([]);
    vi.mocked(questionnaireApi.adminListQuestionBank).mockResolvedValueOnce({
      content: [],
      totalElements: 0,
      totalPages: 1,
      page: 0,
      size: 25,
      metrics: {
        totalQuestions: 0,
        asdQuestions: 0,
        adhdQuestions: 0,
        commonQuestions: 0,
        publishedQuestions: 0,
        archivedQuestions: 0,
      },
    });

    render(<AdminQuestionnairesPage />);

    const createBtn = await screen.findByRole("button", { name: /\+ CREATE QUESTIONNAIRE/i });
    expect(createBtn).toBeInTheDocument();

    await user.click(createBtn);

    expect(screen.getByText("New Screening Instrument")).toBeInTheDocument();
    expect(screen.getByLabelText(/INSTRUMENT CODE/i)).toBeInTheDocument();
  });

  it("opens trilingual view detail drawer for a question", async () => {
    const user = userEvent.setup();
    vi.mocked(questionnaireApi.adminListQuestionnaires).mockResolvedValueOnce([]);
    vi.mocked(questionnaireApi.adminListQuestionBank).mockResolvedValueOnce({
      content: mockQuestions,
      totalElements: 2,
      totalPages: 1,
      page: 0,
      size: 25,
      metrics: {
        totalQuestions: 2,
        asdQuestions: 1,
        adhdQuestions: 1,
        commonQuestions: 0,
        publishedQuestions: 2,
        archivedQuestions: 0,
      },
    });

    render(<AdminQuestionnairesPage />);

    await waitFor(() => {
      expect(screen.getByText("ASD-001")).toBeInTheDocument();
    });

    const viewButtons = screen.getAllByRole("button", { name: /^VIEW$/i });
    await user.click(viewButtons[0]);

    // Drawer should show side-by-side trilingual adaptations
    expect(screen.getByText(/Trilingual Question Text Adaptations/i)).toBeInTheDocument();
    expect(screen.getByText(/ENGLISH \(SOURCE\)/i)).toBeInTheDocument();
    expect(screen.getByText(/हिन्दी \(DEVANAGARI\)/i)).toBeInTheDocument();
    expect(screen.getByText(/HINGLISH \(ROMAN HINDI\)/i)).toBeInTheDocument();
    expect(screen.getByText("जब आपका बच्चा छोटा था, क्या वह जाने-पहचाने लोगों को देखकर मुस्कुराता था?")).toBeInTheDocument();
  });

  it("opens parent preview simulation modal", async () => {
    const user = userEvent.setup();
    vi.mocked(questionnaireApi.adminListQuestionnaires).mockResolvedValueOnce([]);
    vi.mocked(questionnaireApi.adminListQuestionBank).mockResolvedValueOnce({
      content: mockQuestions,
      totalElements: 2,
      totalPages: 1,
      page: 0,
      size: 25,
      metrics: {
        totalQuestions: 2,
        asdQuestions: 1,
        adhdQuestions: 1,
        commonQuestions: 0,
        publishedQuestions: 2,
        archivedQuestions: 0,
      },
    });

    render(<AdminQuestionnairesPage />);

    await waitFor(() => {
      expect(screen.getByText("ASD-001")).toBeInTheDocument();
    });

    const previewButtons = screen.getAllByRole("button", { name: /^PREVIEW$/i });
    await user.click(previewButtons[0]);

    expect(screen.getByText(/CAREGIVER CHATBOT PREVIEW/i)).toBeInTheDocument();
    expect(screen.getByText(/Listen to question/i)).toBeInTheDocument();
    expect(screen.getByText(/Submit Answer \(Preview Only\)/i)).toBeInTheDocument();
  });

  it("opens export PDF modal with category and language options", async () => {
    const user = userEvent.setup();
    vi.mocked(questionnaireApi.adminListQuestionnaires).mockResolvedValueOnce([]);
    vi.mocked(questionnaireApi.adminListQuestionBank).mockResolvedValueOnce({
      content: [],
      totalElements: 0,
      totalPages: 1,
      page: 0,
      size: 25,
      metrics: {
        totalQuestions: 323,
        asdQuestions: 155,
        adhdQuestions: 108,
        commonQuestions: 60,
        publishedQuestions: 323,
        archivedQuestions: 0,
      },
    });

    render(<AdminQuestionnairesPage />);

    const exportBtn = await screen.findByRole("button", { name: /EXPORT PDF/i });
    await user.click(exportBtn);

    expect(screen.getByText("Export Questionnaire Bank")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Generate & Print PDF/i })).toBeInTheDocument();
  });
});
