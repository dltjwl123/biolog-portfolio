import { apiRequest } from "@/api/client";

export interface NotificationResponse {
  notificationId: string;
  type: "IDENTIFICATION_OPINION";
  observationId: string | null;
  opinionId: string | null;
  observationSpeciesName: string;
  opinionSpeciesName: string;
  actorId: number | null;
  actorNickname: string;
  observationDeleted: boolean;
  opinionDeleted: boolean;
  actorDeleted: boolean;
  createdAt: string;
  readAt: string | null;
}

export interface NotificationsResponse {
  notifications: NotificationResponse[];
  nextCursor: string | null;
  unreadCount: number;
}

export interface UnreadNotificationCountResponse {
  unreadCount: number;
}

export type PushPlatform = "ANDROID" | "IOS";

export interface RegisterPushTokenRequest {
  expoPushToken: string;
  platform: PushPlatform;
  previousExpoPushToken?: string;
}

export async function fetchNotifications(
  accessToken: string,
  cursor?: string,
): Promise<NotificationsResponse> {
  const parameters = new URLSearchParams();
  if (cursor) {
    parameters.set("cursor", cursor);
  }
  const query: string = parameters.size > 0 ? `?${parameters.toString()}` : "";
  return apiRequest<NotificationsResponse>(`/api/notifications${query}`, {
    accessToken,
    label: "fetch-notifications",
    logResponseBody: false,
  });
}

export async function fetchUnreadNotificationCount(
  accessToken: string,
): Promise<UnreadNotificationCountResponse> {
  return apiRequest<UnreadNotificationCountResponse>(
    "/api/notifications/unread-count",
    {
      accessToken,
      label: "fetch-unread-notification-count",
      logResponseBody: false,
    },
  );
}

export async function markNotificationRead(
  accessToken: string,
  notificationId: string,
): Promise<NotificationResponse> {
  return apiRequest<NotificationResponse>(
    `/api/notifications/${encodeURIComponent(notificationId)}/read`,
    {
      method: "PATCH",
      accessToken,
      label: "mark-notification-read",
    },
  );
}

export async function markAllNotificationsRead(accessToken: string): Promise<void> {
  return apiRequest<void>("/api/notifications/read-all", {
    method: "PATCH",
    accessToken,
    label: "mark-all-notifications-read",
    logResponseBody: false,
  });
}

export async function registerPushToken(
  accessToken: string,
  request: RegisterPushTokenRequest,
): Promise<void> {
  return apiRequest<void>("/api/notifications/push-token", {
    method: "PUT",
    accessToken,
    json: request,
    label: "register-push-token",
    logResponseBody: false,
  });
}

export async function unregisterPushToken(
  accessToken: string,
  expoPushToken: string,
): Promise<void> {
  return apiRequest<void>("/api/notifications/push-token", {
    method: "DELETE",
    accessToken,
    json: { expoPushToken },
    label: "unregister-push-token",
    logResponseBody: false,
  });
}
