import Constants from "expo-constants";
import * as Notifications from "expo-notifications";
import * as SecureStore from "expo-secure-store";
import { Platform } from "react-native";

import {
  registerPushToken,
  unregisterPushToken,
  type PushPlatform,
} from "@/api/notifications";
import { getNotificationPermissionState } from "@/features/notifications/services/notificationPermissions";

export type PushRegistrationStage = "configuration" | "device" | "expo" | "server" | "storage";

const REGISTRATION_MESSAGES: Record<PushRegistrationStage, string> = {
  configuration: "알림을 켜지 못했어요. 잠시 후 다시 시도해주세요.",
  device: "알림을 켜지 못했어요. 인터넷 연결을 확인하고 다시 시도해주세요.",
  expo: "알림을 켜지 못했어요. 잠시 후 다시 시도해주세요.",
  server: "알림을 켜지 못했어요. 잠시 후 다시 시도해주세요.",
  storage: "알림 설정을 저장하지 못했어요. 다시 시도해주세요.",
};

export class PushRegistrationError extends Error {
  constructor(readonly stage: PushRegistrationStage) {
    super(REGISTRATION_MESSAGES[stage]);
    this.name = "PushRegistrationError";
  }
}

export function getPushRegistrationErrorMessage(error: unknown): string {
  return error instanceof PushRegistrationError
    ? error.message
    : "알림을 켜지 못했어요. 잠시 후 다시 시도해주세요.";
}

// Native registration and Expo's HTTP request can remain pending indefinitely.
// Only token acquisition is timed out; a late result never proceeds to our server.
async function registrationStep<T>(
  stage: PushRegistrationStage,
  operation: () => Promise<T>,
): Promise<T> {
  let timeout: ReturnType<typeof setTimeout> | undefined;
  try {
    return await Promise.race([
      operation(),
      new Promise<never>((_resolve, reject): void => {
        timeout = setTimeout((): void => reject(new PushRegistrationError(stage)), 20_000);
      }),
    ]);
  } catch {
    throw new PushRegistrationError(stage);
  } finally {
    clearTimeout(timeout);
  }
}

const REGISTERED_PUSH_TOKEN_KEY = "biolog.registeredExpoPushToken";

function getProjectId(): string {
  const projectId: unknown =
    Constants.expoConfig?.extra?.eas?.projectId ?? Constants.easConfig?.projectId;
  if (typeof projectId !== "string" || projectId.length === 0) {
    throw new PushRegistrationError("configuration");
  }
  return projectId;
}

function getPushPlatform(): PushPlatform | null {
  if (Platform.OS === "android") {
    return "ANDROID";
  }
  if (Platform.OS === "ios") {
    return "IOS";
  }
  return null;
}

const pendingRegistrations = new Map<string, Promise<void>>();

export async function registerCurrentPushToken(
  accessToken: string,
  devicePushToken?: Notifications.DevicePushToken,
): Promise<void> {
  // Coalesce screen, foreground and native-token events for the same session/token.
  const key: string = JSON.stringify([accessToken, devicePushToken?.data ?? null]);
  const pending: Promise<void> | undefined = pendingRegistrations.get(key);
  if (pending) return pending;
  const registration: Promise<void> = performRegistration(accessToken, devicePushToken);
  pendingRegistrations.set(key, registration);
  try {
    await registration;
  } finally {
    pendingRegistrations.delete(key);
  }
}

async function performRegistration(
  accessToken: string,
  devicePushToken?: Notifications.DevicePushToken,
): Promise<void> {
  const platform: PushPlatform | null = getPushPlatform();
  if (!platform) {
    return;
  }

  const permissionState = await getNotificationPermissionState();
  if (permissionState !== "enabled") {
    return;
  }

  const projectId: string = getProjectId();
  const nativeToken: Notifications.DevicePushToken = devicePushToken ??
    await registrationStep("device", () => Notifications.getDevicePushTokenAsync());
  const expoPushToken: string = (await registrationStep("expo", () =>
    Notifications.getExpoPushTokenAsync({ projectId, devicePushToken: nativeToken }),
  )).data;
  let previousExpoPushToken: string | null;
  try {
    previousExpoPushToken = await SecureStore.getItemAsync(REGISTERED_PUSH_TOKEN_KEY);
  } catch {
    throw new PushRegistrationError("storage");
  }
  try {
    await registerPushToken(accessToken, {
      expoPushToken,
      platform,
      ...(previousExpoPushToken && previousExpoPushToken !== expoPushToken
        ? { previousExpoPushToken }
        : {}),
    });
  } catch {
    throw new PushRegistrationError("server");
  }
  try {
    await SecureStore.setItemAsync(REGISTERED_PUSH_TOKEN_KEY, expoPushToken);
  } catch {
    throw new PushRegistrationError("storage");
  }
}

export async function unregisterCurrentPushToken(
  accessToken: string,
): Promise<void> {
  const expoPushToken = await SecureStore.getItemAsync(
    REGISTERED_PUSH_TOKEN_KEY,
  );
  if (!expoPushToken) {
    return;
  }

  await unregisterPushToken(accessToken, expoPushToken);
  await SecureStore.deleteItemAsync(REGISTERED_PUSH_TOKEN_KEY);
}

export async function synchronizeCurrentPushToken(
  accessToken: string,
): Promise<void> {
  const permissionState = await getNotificationPermissionState();
  if (permissionState === "enabled") {
    await registerCurrentPushToken(accessToken);
    return;
  }
  await unregisterCurrentPushToken(accessToken);
}
