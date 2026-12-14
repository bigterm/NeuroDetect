import type {
  ApiErrorBody,
  CandidateAnswer,
  ChatMessage,
  ConversationProgress,
  ConversationResponse,
  ConversationStatus,
  ConversationSummary,
  DomainProgress,
  InteractionMode,
  MessagePage,
  MessageRole,
  MessageType,
  NextAction,
  Question,
  QuestionOption,
  TranscriptionResponse,
} from "@/types/conversation";

type JsonRecord = Record<string, unknown>;

const conversationStatuses = new Set<ConversationStatus>([
  "INITIALIZING",
  "ACTIVE",
  "PAUSED",
  "COMPLETED",
  "CLOSED",
]);

const nextActions = new Set<NextAction>([
  "AWAIT_USER_INPUT",
  "AWAIT_USER_CONFIRMATION",
  "PAUSED",
  "READY_TO_SUBMIT",
  "SUBMITTED",
  "INSUFFICIENT_INFORMATION",
  "CLINICAL_REVIEW_REQUIRED",
  "CONTENT_UNAVAILABLE",
]);

const messageRoles = new Set<MessageRole>(["SYSTEM", "ASSISTANT", "USER"]);
const messageTypes = new Set<MessageType>([
  "WELCOME",
  "INTAKE_QUESTION",
  "INTAKE_RESPONSE",
  "QUESTION",
  "USER_ANSWER",
  "CLARIFICATION",
  "SYSTEM_NOTICE",
  "COMPLETION_NOTICE",
  "USER_COMMAND",
  "CANDIDATE_PROPOSAL",
]);

export class ContractError extends Error {
  constructor(path: string) {
    super(`Conversation Service returned an invalid value at ${path}.`);
    this.name = "ContractError";
  }
}

function record(value: unknown, path: string): JsonRecord {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    throw new ContractError(path);
  }
  return value as JsonRecord;
}

function string(value: unknown, path: string): string {
  if (typeof value !== "string") throw new ContractError(path);
  return value;
}

function nonEmptyString(value: unknown, path: string): string {
  const result = string(value, path);
  if (!result.trim()) throw new ContractError(path);
  return result;
}

function nullableString(value: unknown, path: string): string | null {
  return value === null || value === undefined ? null : string(value, path);
}

function number(value: unknown, path: string): number {
  if (typeof value !== "number" || !Number.isFinite(value)) throw new ContractError(path);
  return value;
}

function boolean(value: unknown, path: string): boolean {
  if (typeof value !== "boolean") throw new ContractError(path);
  return value;
}

function oneOf<T extends string>(value: unknown, allowed: Set<T>, path: string): T {
  const parsed = string(value, path) as T;
  if (!allowed.has(parsed)) throw new ContractError(path);
  return parsed;
}

function array<T>(value: unknown, path: string, parse: (item: unknown, path: string) => T): T[] {
  if (!Array.isArray(value)) throw new ContractError(path);
  return value.map((item, index) => parse(item, `${path}[${index}]`));
}

function parseMessage(value: unknown, path = "message"): ChatMessage {
  const data = record(value, path);
  return {
    id: nullableString(data.id, `${path}.id`),
    sequenceNumber: number(data.sequenceNumber, `${path}.sequenceNumber`),
    role: oneOf(data.role, messageRoles, `${path}.role`),
    type: oneOf(data.type, messageTypes, `${path}.type`),
    text: string(data.text, `${path}.text`),
    language: nonEmptyString(data.language, `${path}.language`),
    questionId: nullableString(data.questionId, `${path}.questionId`),
    questionnaireCode: nullableString(data.questionnaireCode, `${path}.questionnaireCode`),
    questionnaireVersion:
      data.questionnaireVersion === null || data.questionnaireVersion === undefined
        ? null
        : number(data.questionnaireVersion, `${path}.questionnaireVersion`),
    createdAt: nullableString(data.createdAt, `${path}.createdAt`),
  };
}

function parseOption(value: unknown, path: string): QuestionOption {
  const data = record(value, path);
  return {
    code: nonEmptyString(data.code, `${path}.code`),
    label: nonEmptyString(data.label, `${path}.label`),
  };
}

function parseInteractionMode(value: unknown): InteractionMode {
  if (value === "TEXT_ONLY" || value === "AUDIO_ONLY" || value === "TEXT_AND_AUDIO") {
    return value;
  }
  return "TEXT_AND_AUDIO";
}

function parseQuestion(value: unknown, path = "question"): Question {
  const data = record(value, path);
  return {
    questionId: nonEmptyString(data.questionId, `${path}.questionId`),
    questionnaireCode: nonEmptyString(data.questionnaireCode, `${path}.questionnaireCode`),
    questionnaireVersion: number(data.questionnaireVersion, `${path}.questionnaireVersion`),
    responseFormat: nonEmptyString(data.responseFormat, `${path}.responseFormat`),
    options: array(data.options, `${path}.options`, parseOption),
    contentStatus: nonEmptyString(data.contentStatus, `${path}.contentStatus`),
    voiceReadableText: nullableString(data.voiceReadableText, `${path}.voiceReadableText`),
    exampleText: nullableString(data.exampleText, `${path}.exampleText`),
  };
}

function parseCandidate(value: unknown, path = "candidateAnswer"): CandidateAnswer {
  const data = record(value, path);
  return {
    candidateId: nonEmptyString(data.candidateId, `${path}.candidateId`),
    questionId: nonEmptyString(data.questionId, `${path}.questionId`),
    questionnaireCode: nonEmptyString(data.questionnaireCode, `${path}.questionnaireCode`),
    questionnaireVersion: number(data.questionnaireVersion, `${path}.questionnaireVersion`),
    proposedOptionCode: nonEmptyString(data.proposedOptionCode, `${path}.proposedOptionCode`),
    proposedOptionLabel: nullableString(data.proposedOptionLabel, `${path}.proposedOptionLabel`),
    detectedLanguage: nonEmptyString(data.detectedLanguage, `${path}.detectedLanguage`),
    status: nonEmptyString(data.status, `${path}.status`),
    createdAt: nonEmptyString(data.createdAt, `${path}.createdAt`),
  };
}

export function parseConversationResponse(value: unknown): ConversationResponse {
  const data = record(value, "response");
  return {
    conversationId: nonEmptyString(data.conversationId, "response.conversationId"),
    assessmentId: nonEmptyString(data.assessmentId, "response.assessmentId"),
    conversationStatus: oneOf(
      data.conversationStatus,
      conversationStatuses,
      "response.conversationStatus",
    ),
    assessmentStatus: nonEmptyString(data.assessmentStatus, "response.assessmentStatus"),
    language: nonEmptyString(data.language, "response.language"),
    interactionMode: parseInteractionMode(data.interactionMode),
    nextAction: oneOf(data.nextAction, nextActions, "response.nextAction"),
    message:
      data.message === null || data.message === undefined
        ? null
        : parseMessage(data.message, "response.message"),
    question:
      data.question === null || data.question === undefined
        ? null
        : parseQuestion(data.question, "response.question"),
    candidateAnswer:
      data.candidateAnswer === null || data.candidateAnswer === undefined
        ? null
        : parseCandidate(data.candidateAnswer, "response.candidateAnswer"),
    assessmentVersion: number(data.assessmentVersion, "response.assessmentVersion"),
    submissionReference: nullableString(
      data.submissionReference,
      "response.submissionReference",
    ),
    developmentOnly: boolean(data.developmentOnly, "response.developmentOnly"),
  };
}

export function parseConversationSummary(value: unknown): ConversationSummary {
  const data = record(value, "summary");
  return {
    conversationId: nonEmptyString(data.conversationId, "summary.conversationId"),
    assessmentId: nonEmptyString(data.assessmentId, "summary.assessmentId"),
    participantReference: nullableString(data.participantReference, "summary.participantReference"),
    conversationStatus: oneOf(
      data.conversationStatus,
      conversationStatuses,
      "summary.conversationStatus",
    ),
    assessmentStatus: nonEmptyString(data.assessmentStatus, "summary.assessmentStatus"),
    language: nonEmptyString(data.language, "summary.language"),
    interactionMode: parseInteractionMode(data.interactionMode),
    assessmentVersion: number(data.assessmentVersion, "summary.assessmentVersion"),
    submissionReference: nullableString(
      data.submissionReference,
      "summary.submissionReference",
    ),
    createdAt: nonEmptyString(data.createdAt, "summary.createdAt"),
    updatedAt: nonEmptyString(data.updatedAt, "summary.updatedAt"),
    lastMessageAt: nullableString(data.lastMessageAt, "summary.lastMessageAt"),
    completedAt: nullableString(data.completedAt, "summary.completedAt"),
  };
}

export function parseMessagePage(value: unknown): MessagePage {
  const data = record(value, "messagePage");
  return {
    page: number(data.page, "messagePage.page"),
    size: number(data.size, "messagePage.size"),
    totalElements: number(data.totalElements, "messagePage.totalElements"),
    totalPages: number(data.totalPages, "messagePage.totalPages"),
    messages: array(data.messages, "messagePage.messages", parseMessage),
  };
}

function parseDomain(value: unknown, path: string): DomainProgress {
  const data = record(value, path);
  return {
    domain: nonEmptyString(data.domain, `${path}.domain`),
    status: nonEmptyString(data.status, `${path}.status`),
    resolvedQuestionCount: number(data.resolvedQuestionCount, `${path}.resolvedQuestionCount`),
    applicableQuestionCount: number(
      data.applicableQuestionCount,
      `${path}.applicableQuestionCount`,
    ),
  };
}

export function parseProgress(value: unknown): ConversationProgress {
  const data = record(value, "progress");
  return {
    conversationId: nonEmptyString(data.conversationId, "progress.conversationId"),
    assessmentId: nonEmptyString(data.assessmentId, "progress.assessmentId"),
    assessmentStatus: nonEmptyString(data.assessmentStatus, "progress.assessmentStatus"),
    presentedQuestionCount: number(
      data.presentedQuestionCount,
      "progress.presentedQuestionCount",
    ),
    activeResponseCount: number(data.activeResponseCount, "progress.activeResponseCount"),
    domains: array(data.domains, "progress.domains", parseDomain),
    furtherResponsesNeeded: boolean(
      data.furtherResponsesNeeded,
      "progress.furtherResponsesNeeded",
    ),
    resumable: boolean(data.resumable, "progress.resumable"),
    assessmentVersion: number(data.assessmentVersion, "progress.assessmentVersion"),
  };
}

export function parseTranscriptionResponse(value: unknown): TranscriptionResponse {
  const data = record(value, "transcription");
  const transcript = record(data.transcript, "transcription.transcript");
  const requestedLanguage = oneOf(
    data.requestedLanguage,
    new Set(["auto", "en", "hi", "hi-Latn"] as const),
    "transcription.requestedLanguage",
  );
  const status = oneOf(
    data.status,
    new Set(["TRANSCRIBED"] as const),
    "transcription.status",
  );
  return {
    conversationId: nonEmptyString(data.conversationId, "transcription.conversationId"),
    transcriptionRequestId: nonEmptyString(
      data.transcriptionRequestId,
      "transcription.transcriptionRequestId",
    ),
    status,
    transcript: {
      text: nonEmptyString(transcript.text, "transcription.transcript.text"),
      detectedLanguage: nullableString(
        transcript.detectedLanguage,
        "transcription.transcript.detectedLanguage",
      ),
      editable: boolean(transcript.editable, "transcription.transcript.editable"),
    },
    requestedLanguage,
    model: nonEmptyString(data.model, "transcription.model"),
    durationSeconds: number(data.durationSeconds, "transcription.durationSeconds"),
    inferenceSeconds: number(data.inferenceSeconds, "transcription.inferenceSeconds"),
    processingSeconds: number(data.processingSeconds, "transcription.processingSeconds"),
    requiresUserConfirmation: boolean(
      data.requiresUserConfirmation,
      "transcription.requiresUserConfirmation",
    ),
    warnings: array(data.warnings, "transcription.warnings", (warning, path) =>
      nonEmptyString(warning, path),
    ),
  };
}

export function parseApiError(value: unknown): ApiErrorBody | null {
  try {
    const data = record(value, "error");
    return {
      code: nonEmptyString(data.code, "error.code"),
      message: nonEmptyString(data.message, "error.message"),
      path: nullableString(data.path, "error.path"),
      correlationId: nullableString(data.correlationId, "error.correlationId"),
      timestamp: nullableString(data.timestamp, "error.timestamp"),
    };
  } catch {
    return null;
  }
}
