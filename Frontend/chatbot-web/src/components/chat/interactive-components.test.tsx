import axe from "axe-core";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { CandidateConfirmation } from "@/components/chat/candidate-confirmation";
import { IntakeForm, inferIntakeField } from "@/components/chat/intake-form";
import { ProgressPanel } from "@/components/chat/progress-panel";
import { QuestionForm } from "@/components/chat/question-form";
import type { CandidateAnswer, ConversationProgress, Question } from "@/types/conversation";

const question: Question = {
  questionId: "DEV-COMMON-001",
  questionnaireCode: "DEV_COMMON_FIXTURE",
  questionnaireVersion: 1,
  responseFormat: "SINGLE_CHOICE",
  options: [
    { code: "YES", label: "Yes" },
    { code: "NO", label: "No" },
  ],
  contentStatus: "SYNTHETIC_TEST_ONLY",
};

describe("question and intake controls", () => {
  it("renders labelled radio choices, validates selection, and submits the backend option code", async () => {
    const user = userEvent.setup();
    const onStructuredAnswer = vi.fn();
    const { container } = render(
      <QuestionForm
        conversationId="11111111-1111-4111-8111-111111111111"
        question={question}
        busy={false}
        onStructuredAnswer={onStructuredAnswer}
        onFreeText={vi.fn()}
      />,
    );

    await user.click(screen.getByRole("button", { name: "Submit answer" }));
    expect(screen.getByRole("alert")).toHaveTextContent("Choose one");
    await user.click(screen.getByRole("radio", { name: "Yes" }));
    await user.click(screen.getByRole("button", { name: "Submit answer" }));

    expect(onStructuredAnswer).toHaveBeenCalledWith("YES");
    expect((await axe.run(container, { rules: { "color-contrast": { enabled: false } } })).violations).toEqual([]);
  });

  it("keeps natural-language input separate and sends it for interpretation", async () => {
    const user = userEvent.setup();
    const onFreeText = vi.fn();
    render(
      <QuestionForm
        conversationId="11111111-1111-4111-8111-111111111111"
        question={question}
        busy={false}
        onStructuredAnswer={vi.fn()}
        onFreeText={onFreeText}
      />,
    );

    await user.click(screen.getByRole("tab", { name: "Describe in your words" }));
    await user.type(screen.getByLabelText("Describe what you notice"), "Sometimes after I call twice.");
    await user.click(screen.getByRole("button", { name: "Interpret my answer" }));

    expect(onFreeText).toHaveBeenCalledWith("Sometimes after I call twice.");
  });

  it("validates intake months and sends the exact intake field", async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<IntakeForm field="AGE_MONTHS" busy={false} onSubmit={onSubmit} />);

    await user.type(screen.getByLabelText("Child's current age"), "36");
    await user.click(screen.getByRole("button", { name: "Continue" }));
    expect(onSubmit).toHaveBeenCalledWith({ field: "AGE_MONTHS", integerValue: 36 });
  });

  it("validates intake age in years and months and sends calculated integer months", async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<IntakeForm field="AGE_MONTHS" busy={false} onSubmit={onSubmit} />);

    await user.type(screen.getByLabelText("Child's current age"), "4");
    await user.type(screen.getByLabelText("Months"), "2");
    await user.click(screen.getByRole("button", { name: "Continue" }));
    expect(onSubmit).toHaveBeenCalledWith({ field: "AGE_MONTHS", integerValue: 50 });
  });

  it("maps only the backend's known intake prompts", () => {
    expect(inferIntakeField("Please enter the child's age in months.")).toBe("AGE_MONTHS");
    expect(inferIntakeField("Please enter the child's age (years and months).")).toBe("AGE_MONTHS");
    expect(inferIntakeField("Please enter the district or coarse geographical area.")).toBe("DISTRICT");
    expect(inferIntakeField("At what age in months were concerns first noticed?")).toBe(
      "FIRST_CONCERN_AGE_MONTHS",
    );
    expect(
      inferIntakeField("At what age were developmental or behavioral concerns first noticed (years and months)?"),
    ).toBe("FIRST_CONCERN_AGE_MONTHS");
    expect(inferIntakeField("Select one or more presenting concerns: NOT_SURE.")).toBe(
      "PRESENTING_CONCERNS",
    );
    expect(inferIntakeField("Unknown future prompt")).toBeNull();
  });
});

describe("candidate confirmation", () => {
  const candidate: CandidateAnswer = {
    candidateId: "44444444-4444-4444-8444-444444444444",
    questionId: question.questionId,
    questionnaireCode: question.questionnaireCode,
    questionnaireVersion: 1,
    proposedOptionCode: "YES",
    proposedOptionLabel: "Yes",
    detectedLanguage: "en",
    status: "PENDING_CONFIRMATION",
    createdAt: "2026-11-19T08:01:00Z",
  };

  it("does not auto-confirm and offers explicit confirm and change actions", async () => {
    const user = userEvent.setup();
    const onConfirm = vi.fn();
    const onChange = vi.fn();
    const { container } = render(
      <CandidateConfirmation
        candidate={candidate}
        busy={false}
        onConfirm={onConfirm}
        onChange={onChange}
      />,
    );

    expect(onConfirm).not.toHaveBeenCalled();
    expect(screen.getByText(/has not been sent to Assessment Service yet/i)).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Confirm “Yes”" }));
    expect(onConfirm).toHaveBeenCalledOnce();
    await user.click(screen.getByRole("button", { name: "Change answer" }));
    expect(onChange).toHaveBeenCalledOnce();
    expect((await axe.run(container, { rules: { "color-contrast": { enabled: false } } })).violations).toEqual([]);
  });
});

describe("progress", () => {
  it("shows confirmed answers against the selected questionnaire total", () => {
    const progress: ConversationProgress = {
      conversationId: "11111111-1111-4111-8111-111111111111",
      assessmentId: "22222222-2222-4222-8222-222222222222",
      assessmentStatus: "IN_PROGRESS",
      presentedQuestionCount: 5,
      activeResponseCount: 3,
      domains: [
        {
          domain: "DEVELOPMENTAL_HISTORY",
          status: "PARTIAL",
          resolvedQuestionCount: 3,
          applicableQuestionCount: 5,
        },
      ],
      furtherResponsesNeeded: true,
      resumable: false,
      assessmentVersion: 7,
    };
    render(<ProgressPanel progress={progress} conversationId={progress.conversationId} />);

    expect(screen.getByText("In Progress")).toBeInTheDocument();
    expect(screen.getByText("Questions presented").previousSibling).toHaveTextContent("5");
    expect(screen.getByLabelText("3 of 5 questions answered")).toBeInTheDocument();
    expect(screen.getByText(/selected published questionnaire/i)).toBeInTheDocument();
  });
});
