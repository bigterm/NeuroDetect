export interface ParticipantView {
  userId: string;
  role: string;
  displayName: string | null;
  active: boolean;
  lastReadAt: string | null;
}

export interface ThreadSummary {
  id: string;
  caseId: string;
  childId: string | null;
  caseReference: string | null;
  threadType: string;
  status: "ACTIVE" | "READ_ONLY" | "CLOSED" | "ARCHIVED" | string;
  createdAt: string;
  lastMessageAt: string | null;
  lastMessagePreview: string | null;
  unreadCount: number;
  participants: ParticipantView[];
}

export interface PagedThreads {
  content: ThreadSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  totalUnreadCount: number;
}

export interface MessageItem {
  id: string;
  threadId: string;
  senderUserId: string;
  senderRole: string;
  messageType: string;
  body: string;
  clientMessageId: string;
  status: string;
  replyToMessageId: string | null;
  createdAt: string;
}

export interface PagedMessages {
  content: MessageItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

async function handleJson<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let message = "Messaging service is temporarily unavailable.";
    try {
      const err = (await res.json()) as { message?: string };
      if (err?.message) message = err.message;
    } catch {
      // fallback
    }
    throw new Error(message);
  }
  return (await res.json()) as T;
}

export const messagingApi = {
  async listThreads(page = 0, size = 25): Promise<PagedThreads> {
    const res = await fetch(`/api/messaging/threads?page=${page}&size=${size}`, { cache: "no-store" });
    return handleJson<PagedThreads>(res);
  },

  async createOrFindThread(payload: {
    caseId: string;
    threadType?: string;
    recipientUserId?: string;
    recipientDisplayName?: string;
  }): Promise<ThreadSummary> {
    const res = await fetch("/api/messaging/threads", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    return handleJson<ThreadSummary>(res);
  },

  async listMessages(threadId: string, page = 0, size = 50): Promise<PagedMessages> {
    const res = await fetch(`/api/messaging/threads/${encodeURIComponent(threadId)}/messages?page=${page}&size=${size}`, {
      cache: "no-store",
    });
    return handleJson<PagedMessages>(res);
  },

  async sendMessage(threadId: string, body: string, clientMessageId?: string): Promise<MessageItem> {
    const res = await fetch(`/api/messaging/threads/${encodeURIComponent(threadId)}/messages`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        body,
        clientMessageId: clientMessageId ?? crypto.randomUUID(),
      }),
    });
    return handleJson<MessageItem>(res);
  },

  async markRead(threadId: string, lastReadMessageId?: string): Promise<number> {
    const res = await fetch(`/api/messaging/threads/${encodeURIComponent(threadId)}/read`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ lastReadMessageId }),
    });
    const data = await handleJson<{ unreadCount: number }>(res);
    return data.unreadCount ?? 0;
  },

  async unreadCount(): Promise<number> {
    const res = await fetch("/api/messaging/unread-count", { cache: "no-store" });
    const data = await handleJson<{ unreadCount: number }>(res);
    return data.unreadCount ?? 0;
  },

  async closeThread(threadId: string, reason?: string): Promise<ThreadSummary> {
    const res = await fetch(`/api/messaging/threads/${encodeURIComponent(threadId)}/close`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ reason }),
    });
    return handleJson<ThreadSummary>(res);
  },

  async reopenThread(threadId: string): Promise<ThreadSummary> {
    const res = await fetch(`/api/messaging/threads/${encodeURIComponent(threadId)}/reopen`, {
      method: "POST",
    });
    return handleJson<ThreadSummary>(res);
  },
};
