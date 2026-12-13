export interface NotificationItem {
  id: string;
  notificationType: string;
  title: string;
  body: string;
  priority: "NORMAL" | "IMPORTANT" | "URGENT_SYSTEM" | string;
  relatedResourceType: string | null;
  relatedResourceId: string | null;
  actionPath: string | null;
  read: boolean;
  readAt: string | null;
  archived: boolean;
  createdAt: string;
}

export interface PagedNotifications {
  content: NotificationItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  unreadCount: number;
}

export interface NotificationPreferenceItem {
  notificationType: string;
  channel: string;
  enabled: boolean;
  mandatory: boolean;
}

async function handleJson<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let message = "Notification service is temporarily unavailable.";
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

export const notificationApi = {
  async list(status: "all" | "unread" | "read" | "archived" = "all", page = 0, size = 20): Promise<PagedNotifications> {
    const res = await fetch(`/api/notifications?status=${encodeURIComponent(status)}&page=${page}&size=${size}`, {
      cache: "no-store",
    });
    return handleJson<PagedNotifications>(res);
  },

  async unreadCount(): Promise<number> {
    const res = await fetch("/api/notifications/unread-count", { cache: "no-store" });
    const data = await handleJson<{ unreadCount: number }>(res);
    return data.unreadCount ?? 0;
  },

  async markRead(id: string): Promise<NotificationItem> {
    const res = await fetch(`/api/notifications/${encodeURIComponent(id)}/read`, { method: "POST" });
    return handleJson<NotificationItem>(res);
  },

  async markAllRead(): Promise<number> {
    const res = await fetch("/api/notifications/read-all", { method: "POST" });
    const data = await handleJson<{ unreadCount: number }>(res);
    return data.unreadCount ?? 0;
  },

  async archive(id: string): Promise<NotificationItem> {
    const res = await fetch(`/api/notifications/${encodeURIComponent(id)}/archive`, { method: "POST" });
    return handleJson<NotificationItem>(res);
  },

  async getPreferences(): Promise<NotificationPreferenceItem[]> {
    const res = await fetch("/api/notifications/preferences", { cache: "no-store" });
    return handleJson<NotificationPreferenceItem[]>(res);
  },

  async updatePreferences(preferences: NotificationPreferenceItem[]): Promise<NotificationPreferenceItem[]> {
    const res = await fetch("/api/notifications/preferences", {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ preferences }),
    });
    return handleJson<NotificationPreferenceItem[]>(res);
  },
};
