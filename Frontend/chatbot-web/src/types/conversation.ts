export type SupportedLanguage = "en" | "hi" | "hi-Latn";

export type InteractionMode = "TEXT_ONLY" | "TEXT_AND_AUDIO" | "AUDIO_ONLY";

export type ConversationStatus =
  | "INITIALIZING"
  | "ACTIVE"
  | "PAUSED"
  | "COMPLETED"
  | "CLOSED";

export type NextAction =
  | "AWAIT_USER_INPUT"
  | "AWAIT_USER_CONFIRMATION"
  | "PAUSED"
  | "READY_TO_SUBMIT"
  | "SUBMITTED"
  | "INSUFFICIENT_INFORMATION"
  | "CLINICAL_REVIEW_REQUIRED"
  | "CONTENT_UNAVAILABLE";

export type MessageRole = "SYSTEM" | "ASSISTANT" | "USER";

export type MessageType =
  | "WELCOME"
  | "INTAKE_QUESTION"
  | "INTAKE_RESPONSE"
  | "QUESTION"
  | "USER_ANSWER"
  | "CLARIFICATION"
  | "SYSTEM_NOTICE"
  | "COMPLETION_NOTICE"
  | "USER_COMMAND"
  | "CANDIDATE_PROPOSAL";

export interface ChatMessage {
  id: string | null;
  sequenceNumber: number;
  role: MessageRole;
  type: MessageType;
  text: string;
  language: string;
  questionId: string | null;
  questionnaireCode: string | null;
  questionnaireVersion: number | null;
  createdAt: string | null;
}

export interface QuestionOption {
  code: string;
  label: string;
}

export interface Question {
  questionId: string;
  questionnaireCode: string;
  questionnaireVersion: number;
  responseFormat: string;
  options: QuestionOption[];
  contentStatus: string;
  voiceReadableText?: string | null;
  exampleText?: string | null;
}

export interface CandidateAnswer {
  candidateId: string;
  questionId: string;
  questionnaireCode: string;
  questionnaireVersion: number;
  proposedOptionCode: string;
  proposedOptionLabel: string | null;
  detectedLanguage: string;
  status: string;
  createdAt: string;
}

export interface ConversationResponse {
  conversationId: string;
  assessmentId: string;
  conversationStatus: ConversationStatus;
  assessmentStatus: string;
  language: string;
  interactionMode?: InteractionMode;
  nextAction: NextAction;
  message: ChatMessage | null;
  question: Question | null;
  candidateAnswer: CandidateAnswer | null;
  assessmentVersion: number;
  submissionReference: string | null;
  developmentOnly: boolean;
}

export interface ConversationSummary {
  conversationId: string;
  assessmentId: string;
  participantReference: string | null;
  conversationStatus: ConversationStatus;
  assessmentStatus: string;
  language: string;
  interactionMode?: InteractionMode;
  assessmentVersion: number;
  submissionReference: string | null;
  createdAt: string;
  updatedAt: string;
  lastMessageAt: string | null;
  completedAt: string | null;
}

export interface MessagePage {
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  messages: ChatMessage[];
}

export interface DomainProgress {
  domain: string;
  status: string;
  resolvedQuestionCount: number;
  applicableQuestionCount: number;
}

export interface ConversationProgress {
  conversationId: string;
  assessmentId: string;
  assessmentStatus: string;
  presentedQuestionCount: number;
  activeResponseCount: number;
  domains: DomainProgress[];
  furtherResponsesNeeded: boolean;
  resumable: boolean;
  assessmentVersion: number;
}

export interface ApiErrorBody {
  code: string;
  message: string;
  path: string | null;
  correlationId: string | null;
  timestamp: string | null;
}

export interface TranscriptionResponse {
  conversationId: string;
  transcriptionRequestId: string;
  status: "TRANSCRIBED";
  transcript: {
    text: string;
    detectedLanguage: string | null;
    editable: boolean;
  };
  requestedLanguage: SupportedLanguage | "auto";
  model: string;
  durationSeconds: number;
  inferenceSeconds: number;
  processingSeconds: number;
  requiresUserConfirmation: boolean;
  warnings: string[];
}

export interface StartConversationRequest {
  language: SupportedLanguage;
  clientRequestId: string;
  assessmentId?: string;
  participantReference?: string;
  questionnaireCode?: "CASST_ASD_PARENT" | "CASST_ADHD_PARENT" | "CASST_COMBINED_PARENT";
  questionnaireVersion?: number;
  interactionMode?: InteractionMode;
}

export interface UpdatePreferencesRequest {
  language?: SupportedLanguage;
  interactionMode?: InteractionMode;
}

export type IntakeField =
  | "AGE_MONTHS"
  | "DISTRICT"
  | "FIRST_CONCERN_AGE_MONTHS"
  | "PRESENTING_CONCERNS";

export type PresentingConcern =
  | "SOCIAL_COMMUNICATION"
  | "PEER_INTERACTION"
  | "ATTENTION_CONCENTRATION"
  | "HYPERACTIVITY_IMPULSIVITY"
  | "ROUTINES_REPETITIVE_BEHAVIOUR"
  | "SENSORY_BEHAVIOUR"
  | "MULTIPLE_CONCERNS"
  | "NOT_SURE";

export interface IntakeResponsePayload {
  field: IntakeField;
  integerValue?: number;
  textValue?: string;
  values?: PresentingConcern[];
}

export interface StructuredAnswerPayload {
  optionCode?: string;
  answerStatus?: "ANSWERED" | "NOT_APPLICABLE" | "UNRESOLVED";
}

export type MessageRequest =
  | {
      clientRequestId: string;
      inputType: "INTAKE_RESPONSE";
      intake: IntakeResponsePayload;
    }
  | {
      clientRequestId: string;
      inputType: "STRUCTURED_ANSWER";
      questionId: string;
      questionnaireVersion: number;
      answer: StructuredAnswerPayload;
    }
  | {
      clientRequestId: string;
      inputType: "FREE_TEXT";
      text: string;
    }
  | {
      clientRequestId: string;
      inputType: "USER_COMMAND";
      command: "HELP" | "CONFIRM" | "REJECT";
    };
