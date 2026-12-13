import { expect, test, type Page } from "@playwright/test";

const conversationId = "11111111-1111-4111-8111-111111111111";
const assessmentId = "22222222-2222-4222-8222-222222222222";
const questionText = "Does your child respond when called?";

test("live stack completes start, intake, adaptive answers, LLM confirmation, pause/resume, history and submission", async ({ page }) => {
  test.setTimeout(180_000);
  await page.goto("/");

  await expect(page.getByRole("heading", { name: /a calmer way to share/i })).toBeVisible();
  await expect(page.getByLabel("Questionnaire language")).toHaveValue("en");
  await expect(page.getByText(/does not provide a medical diagnosis/i)).toBeVisible();
  await page.screenshot({ path: "/tmp/neurodetect-welcome-desktop.png", fullPage: true });

  for (const language of ["hi", "hi-Latn"]) {
    const unavailable = await page.request.post("/api/conversations", {
      data: { language, clientRequestId: `e2e-language-${language}-${Date.now()}` },
    });
    expect(unavailable.status()).toBe(409);
    expect((await unavailable.json()).code).toBe("TRANSLATION_UNAVAILABLE");
  }

  await page.getByRole("button", { name: "Start assessment" }).click();
  await page.waitForURL(/\/chat\/[0-9a-f-]+$/);
  const liveConversationId = page.url().split("/").at(-1)!;
  expect(liveConversationId).toMatch(/^[0-9a-f-]{36}$/);

  await page.getByLabel("Child's current age").fill("96");
  await page.getByRole("button", { name: "Continue" }).click();
  await page.getByLabel("District or coarse area").fill("Synthetic District");
  await page.getByRole("button", { name: "Continue" }).click();
  await page.getByLabel("Age when concerns were first noticed").fill("36");
  await page.getByRole("button", { name: "Continue" }).click();
  await page.getByRole("checkbox", { name: "Multiple concerns" }).check();
  await page.getByRole("button", { name: "Continue" }).click();

  await expect(
    page.getByRole("heading", {
      name: "Synthetic development fixture only: confirm the general context item.",
    }),
  ).toBeVisible();

  const beforeQuestionAudio = await getProgress(page, liveConversationId);
  expect(beforeQuestionAudio.activeResponseCount).toBe(0);
  const audioPlaybackStartedAt = performance.now();
  await page.getByRole("button", { name: "Listen to question" }).click();
  const explicitPlay = page.getByRole("button", { name: "Play question audio" });
  const pauseAudio = page.getByRole("button", { name: "Pause question audio" });
  await expect(explicitPlay.or(pauseAudio)).toBeVisible({ timeout: 35_000 });
  if (await explicitPlay.isVisible()) await explicitPlay.click();
  await expect(page.getByRole("button", { name: "Pause question audio" })).toBeVisible({ timeout: 35_000 });
  await expect.poll(
    () => page.locator("audio").evaluate((audio: HTMLAudioElement) => audio.currentTime),
    { timeout: 10_000 },
  ).toBeGreaterThan(0);
  console.log(`TTS_PLAYBACK_STARTUP_MS=${Math.round(performance.now() - audioPlaybackStartedAt)}`);
  await page.getByRole("button", { name: "Pause question audio" }).click();
  await expect(page.getByRole("button", { name: "Resume question audio" })).toBeVisible();
  const pausedAt = await page.locator("audio").evaluate((audio: HTMLAudioElement) => audio.currentTime);
  await page.waitForTimeout(350);
  const stillPausedAt = await page.locator("audio").evaluate((audio: HTMLAudioElement) => audio.currentTime);
  expect(Math.abs(stillPausedAt - pausedAt)).toBeLessThan(0.05);
  await page.getByRole("button", { name: "Resume question audio" }).click();
  await expect(page.getByRole("button", { name: "Replay question audio" })).toBeVisible({ timeout: 15_000 });
  await page.getByRole("button", { name: "Replay question audio" }).click();
  await expect(page.getByRole("button", { name: "Pause question audio" })).toBeVisible();

  const currentForAudio = await (await page.request.get(
    `/api/conversations/${liveConversationId}/current`,
  )).json();
  const cachedAudio = await page.request.get(
    `/api/conversations/${liveConversationId}/questions/${currentForAudio.question.questionId}/audio?questionnaireVersion=${currentForAudio.question.questionnaireVersion}&language=en`,
    { headers: { Accept: "audio/wav, application/json;q=0.9" } },
  );
  expect(cachedAudio.ok()).toBe(true);
  expect(cachedAudio.headers()["content-type"]).toContain("audio/wav");
  expect(cachedAudio.headers()["x-tts-cache"]).toBe("HIT");
  const unavailableLanguage = await page.request.get(
    `/api/conversations/${liveConversationId}/questions/${currentForAudio.question.questionId}/audio?questionnaireVersion=${currentForAudio.question.questionnaireVersion}&language=hi`,
    { headers: { Accept: "audio/wav, application/json;q=0.9" } },
  );
  expect(unavailableLanguage.status()).toBe(422);
  expect((await unavailableLanguage.json()).code).toBe("TTS_LANGUAGE_UNAVAILABLE");
  expect((await getProgress(page, liveConversationId)).activeResponseCount).toBe(0);

  const summaryResponse = await page.request.get(`/api/conversations/${liveConversationId}`);
  expect(summaryResponse.ok()).toBe(true);
  const summary = await summaryResponse.json();
  const liveAssessmentId = summary.assessmentId as string;
  const assessmentResponse = await page.request.get(
    `http://127.0.0.1:8082/api/v1/assessments/${liveAssessmentId}`,
  );
  expect(assessmentResponse.ok()).toBe(true);
  expect(await assessmentResponse.json()).toMatchObject({
    ageMonths: 96,
    district: "Synthetic District",
    firstConcernAgeMonths: 36,
    presentingConcerns: ["MULTIPLE_CONCERNS"],
    status: "IN_PROGRESS",
  });

  const previousQuestionAudio = await page.locator("audio").elementHandle();
  await page.getByRole("radio", { name: "No (synthetic fixture)" }).check();
  await page.getByRole("button", { name: "Submit answer" }).click();
  await expect(
    page.getByRole("heading", {
      name: "Synthetic development fixture only: confirm the functional-context item.",
    }),
  ).toBeVisible();
  expect(await page.locator("audio").getAttribute("src")).toBeNull();
  expect(await previousQuestionAudio?.evaluate((audio: HTMLAudioElement) => audio.paused)).toBe(true);

  await page.getByRole("button", { name: "Pause assessment" }).click();
  await expect(page.getByRole("heading", { name: "Your confirmed answers are preserved" })).toBeVisible();
  const pausedUrl = page.url();
  await page.reload();
  expect(page.url()).toBe(pausedUrl);
  await expect(page.getByRole("heading", { name: "Your confirmed answers are preserved" })).toBeVisible();
  await expect(page.getByText("No (synthetic fixture)").first()).toBeVisible();
  await page.getByRole("button", { name: "Resume assessment" }).click();
  await expect(
    page.getByRole("heading", {
      name: "Synthetic development fixture only: confirm the functional-context item.",
    }),
  ).toBeVisible();

  const beforeCandidate = await getProgress(page, liveConversationId);
  expect(beforeCandidate.activeResponseCount).toBe(1);
  await page.getByRole("tab", { name: "Describe in your words" }).click();
  await page.getByLabel("Describe what you notice").fill("Yes, this happens in the synthetic example.");
  await page.getByRole("button", { name: "Interpret my answer" }).click();
  await expect(page.getByText("Local AI suggestion")).toBeVisible({ timeout: 70_000 });
  expect((await getProgress(page, liveConversationId)).activeResponseCount).toBe(1);
  await page.getByRole("button", { name: /Confirm “Yes \(synthetic fixture\)”/ }).click();
  await expect.poll(async () => (await getProgress(page, liveConversationId)).activeResponseCount).toBe(2);

  await page.getByLabel("Questionnaire language").selectOption("hi-Latn");
  await expect(page.getByText("Reviewed translation is unavailable")).toBeVisible();
  await page.getByRole("button", { name: "Keep English" }).click();

  for (let index = 0; index < 8; index += 1) {
    const submitAssessment = page.getByRole("button", { name: "Submit assessment" });
    if (await submitAssessment.isVisible().catch(() => false)) break;
    const heading = page.locator("#current-question");
    const previousQuestion = (await heading.textContent())?.trim() ?? "";
    await page.getByRole("radio", { name: "No (synthetic fixture)" }).check();
    await page.getByRole("button", { name: "Submit answer" }).click();
    await page.waitForFunction(
      (previous) => {
        const currentText = document.querySelector("#current-question")?.textContent?.trim();
        return !currentText || currentText !== previous;
      },
      previousQuestion,
    );
  }

  await expect(page.getByRole("heading", { name: "Your responses are ready to submit" })).toBeVisible();
  let submitRequestBody: { clientRequestId: string } | null = null;
  page.on("request", (request) => {
    if (request.method() === "POST" && request.url().endsWith("/submit")) {
      submitRequestBody = request.postDataJSON() as { clientRequestId: string };
    }
  });
  await page.getByRole("button", { name: "Submit assessment" }).click();
  await expect(page.getByRole("heading", { name: "The questionnaire workflow is complete" })).toBeVisible();

  const submitted = await page.request.get(`/api/conversations/${liveConversationId}/current`);
  const submittedBody = await submitted.json();
  expect(submittedBody).toMatchObject({ assessmentStatus: "SUBMITTED", nextAction: "SUBMITTED" });
  expect(submittedBody.submissionReference).toBeTruthy();
  expect(submitRequestBody).not.toBeNull();
  const replay = await page.request.post(`/api/conversations/${liveConversationId}/submit`, {
    data: submitRequestBody!,
  });
  expect(replay.ok()).toBe(true);
  expect((await replay.json()).submissionReference).toBe(submittedBody.submissionReference);

  const history = await page.request.get(
    `/api/conversations/${liveConversationId}/messages?page=0&size=100`,
  );
  const historyBody = await history.json();
  expect(historyBody.totalElements).toBeGreaterThan(10);
  expect(new Set(historyBody.messages.map((message: { id: string }) => message.id)).size).toBe(
    historyBody.messages.length,
  );
  await page.screenshot({ path: "/tmp/neurodetect-completion-desktop.png", fullPage: true });
  console.log(`LIVE_E2E conversation=${liveConversationId} assessment=${liveAssessmentId} messages=${historyBody.totalElements}`);
});

test("live browser voice recording stays unconfirmed until transcript and candidate confirmation", async ({ page }) => {
  test.skip(!process.env.NEURODETECT_FAKE_AUDIO_FILE, "Requires an explicit synthetic browser audio fixture.");
  test.setTimeout(180_000);
  await page.goto("/");
  await page.getByRole("button", { name: "Start assessment" }).click();
  await page.waitForURL(/\/chat\/[0-9a-f-]+$/);
  const liveConversationId = page.url().split("/").at(-1)!;

  await page.getByLabel("Child's current age").fill("96");
  await page.getByRole("button", { name: "Continue" }).click();
  await page.getByLabel("District or coarse area").fill("Synthetic District");
  await page.getByRole("button", { name: "Continue" }).click();
  await page.getByLabel("Age when concerns were first noticed").fill("36");
  await page.getByRole("button", { name: "Continue" }).click();
  await page.getByRole("checkbox", { name: "Multiple concerns" }).check();
  await page.getByRole("button", { name: "Continue" }).click();

  await page.getByRole("tab", { name: "Describe in your words" }).click();
  expect((await getProgress(page, liveConversationId)).activeResponseCount).toBe(0);
  await page.getByRole("button", { name: "Record a short answer" }).click();
  await expect(page.getByText("Recording", { exact: true })).toBeVisible();
  await page.waitForTimeout(3_700);
  await page.getByRole("button", { name: "Stop recording" }).click();
  await expect(page.getByText("Recording ready", { exact: true })).toBeVisible();
  await page.getByRole("button", { name: "Transcribe recording" }).click();

  const transcript = page.getByLabel("Review and edit the recognized words");
  await expect(transcript).toBeVisible({ timeout: 30_000 });
  await expect(transcript).toHaveValue(/My child sometimes finds it difficult to stay focused/i);
  expect((await getProgress(page, liveConversationId)).activeResponseCount).toBe(0);
  await transcript.fill("No, this does not happen in the synthetic example.");
  await page.getByRole("button", { name: "Confirm transcript" }).click();

  await expect(page.getByText("Local AI suggestion")).toBeVisible({ timeout: 70_000 });
  expect((await getProgress(page, liveConversationId)).activeResponseCount).toBe(0);
  await page.getByRole("button", { name: /Confirm “No \(synthetic fixture\)”/ }).click();
  await expect.poll(async () => (await getProgress(page, liveConversationId)).activeResponseCount).toBe(1);
  await expect(
    page.getByRole("heading", {
      name: "Synthetic development fixture only: confirm the functional-context item.",
    }),
  ).toBeVisible();
  await page.screenshot({ path: "/tmp/neurodetect-voice-confirmed.png", fullPage: true });
  console.log(`LIVE_VOICE_E2E conversation=${liveConversationId}`);
});

test("welcome and language fallback fit a mobile viewport without horizontal overflow", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/");
  await page.getByLabel("Questionnaire language").selectOption("hi");

  await expect(page.getByText("Hindi content is not available yet")).toBeVisible();
  await expect(page.getByRole("button", { name: "Start assessment" })).toBeDisabled();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await page.screenshot({ path: "/tmp/neurodetect-welcome-mobile.png", fullPage: true });
});

test("a conversation-service outage is explained without losing the retry action", async ({ page }) => {
  await page.route("**/api/conversations", async (route) => {
    await route.fulfill({
      status: 503,
      contentType: "application/json",
      body: JSON.stringify({
        code: "CONVERSATION_SERVICE_UNAVAILABLE",
        message: "Conversation Service is unavailable.",
        correlationId: "e2e-outage-reference",
      }),
    });
  });

  await page.goto("/");
  await page.getByRole("button", { name: "Start assessment" }).click();

  const outageAlert = page.getByRole("alert", { name: "The conversation service is unavailable" });
  await expect(outageAlert).toContainText("The conversation service is unavailable");
  await expect(outageAlert).toContainText("e2e-outage-reference");
  await expect(page.getByRole("button", { name: "Retry start" })).toBeVisible();
});

test("synthetic backend-contract fixture renders chat, progress, language notice and pause", async ({ page }) => {
  await installSyntheticConversationFixture(page);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto(`/chat/${conversationId}`);

  await expect(page.getByRole("heading", { name: questionText })).toBeVisible();
  await expect(page.getByRole("radio", { name: "Yes" })).toBeVisible();
  await expect(page.getByText("Questions presented").locator("..").getByText("1")).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);

  await page.getByLabel("Questionnaire language").selectOption("hi-Latn");
  await expect(page.getByText("Reviewed translation is unavailable")).toBeVisible();
  await page.getByRole("button", { name: "Pause assessment" }).click();
  await expect(page.getByRole("heading", { name: "Your confirmed answers are preserved" })).toBeVisible();
  await page.screenshot({ path: "/tmp/neurodetect-chat-mobile.png", fullPage: true });
});

async function installSyntheticConversationFixture(page: Page) {
  const current = {
    conversationId,
    assessmentId,
    conversationStatus: "ACTIVE",
    assessmentStatus: "IN_PROGRESS",
    language: "en",
    nextAction: "AWAIT_USER_INPUT",
    message: questionMessage(),
    question: {
      questionId: "DEV-COMMON-001",
      questionnaireCode: "DEV_COMMON_FIXTURE",
      questionnaireVersion: 1,
      responseFormat: "SINGLE_CHOICE",
      options: [
        { code: "YES", label: "Yes" },
        { code: "NO", label: "No" },
      ],
      contentStatus: "SYNTHETIC_TEST_ONLY",
    },
    candidateAnswer: null,
    assessmentVersion: 2,
    submissionReference: null,
    developmentOnly: true,
  };

  await page.route("**/api/conversations/**", async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname;
    let body: unknown;

    if (request.method() === "POST" && path.endsWith("/pause")) {
      body = {
        ...current,
        conversationStatus: "PAUSED",
        assessmentStatus: "PAUSED",
        nextAction: "PAUSED",
        message: {
          ...questionMessage(),
          id: "55555555-5555-4555-8555-555555555555",
          sequenceNumber: 3,
          type: "SYSTEM_NOTICE",
          text: "The conversation is paused. Confirmed assessment answers have been preserved.",
        },
      };
    } else if (path.endsWith("/current")) {
      body = current;
    } else if (path.endsWith("/progress")) {
      body = {
        conversationId,
        assessmentId,
        assessmentStatus: "IN_PROGRESS",
        presentedQuestionCount: 1,
        activeResponseCount: 0,
        domains: [],
        furtherResponsesNeeded: true,
        resumable: false,
        assessmentVersion: 2,
      };
    } else if (path.endsWith("/messages")) {
      body = {
        page: 0,
        size: 50,
        totalElements: 2,
        totalPages: 1,
        messages: [
          {
            id: "44444444-4444-4444-8444-444444444444",
            sequenceNumber: 1,
            role: "ASSISTANT",
            type: "WELCOME",
            text: "Welcome to the synthetic development assessment.",
            language: "en",
            questionId: null,
            questionnaireCode: null,
            questionnaireVersion: null,
            createdAt: "2026-11-19T07:55:00Z",
          },
          questionMessage(),
        ],
      };
    } else {
      body = {
        conversationId,
        assessmentId,
        participantReference: null,
        conversationStatus: "ACTIVE",
        assessmentStatus: "IN_PROGRESS",
        language: "en",
        assessmentVersion: 2,
        submissionReference: null,
        createdAt: "2026-11-19T07:55:00Z",
        updatedAt: "2026-11-19T08:00:00Z",
        lastMessageAt: "2026-11-19T08:00:00Z",
        completedAt: null,
      };
    }

    await route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify(body) });
  });
}

async function getProgress(page: Page, id: string) {
  const response = await page.request.get(`/api/conversations/${id}/progress`);
  expect(response.ok()).toBe(true);
  return (await response.json()) as { activeResponseCount: number };
}

function questionMessage() {
  return {
    id: "33333333-3333-4333-8333-333333333333",
    sequenceNumber: 2,
    role: "ASSISTANT",
    type: "QUESTION",
    text: questionText,
    language: "en",
    questionId: "DEV-COMMON-001",
    questionnaireCode: "DEV_COMMON_FIXTURE",
    questionnaireVersion: 1,
    createdAt: "2026-11-19T08:00:00Z",
  };
}
