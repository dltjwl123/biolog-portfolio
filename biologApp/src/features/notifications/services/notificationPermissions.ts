import * as Notifications from "expo-notifications";
import { Platform } from "react-native";

export const IDENTIFICATION_NOTIFICATION_CHANNEL_ID =
  "identification-opinions";

export type NotificationPermissionState =
  | "enabled"
  | "requestable"
  | "blocked";

function isIosPermissionEnabled(
  status: Notifications.NotificationPermissionsStatus,
): boolean {
  const iosStatus = status.ios?.status;
  return (
    iosStatus === Notifications.IosAuthorizationStatus.AUTHORIZED ||
    iosStatus === Notifications.IosAuthorizationStatus.PROVISIONAL ||
    iosStatus === Notifications.IosAuthorizationStatus.EPHEMERAL
  );
}

function toPermissionState(
  status: Notifications.NotificationPermissionsStatus,
): NotificationPermissionState {
  if (status.granted || isIosPermissionEnabled(status)) {
    return "enabled";
  }
  return status.canAskAgain ? "requestable" : "blocked";
}

export async function ensureIdentificationNotificationChannel(): Promise<void> {
  if (Platform.OS !== "android") {
    return;
  }
  await Notifications.setNotificationChannelAsync(
    IDENTIFICATION_NOTIFICATION_CHANNEL_ID,
    {
      name: "커뮤니티 의견",
      description: "내 관찰에 새로운 커뮤니티 의견이 달렸을 때 받는 알림",
      importance: Notifications.AndroidImportance.HIGH,
      enableVibrate: true,
      showBadge: true,
    },
  );
}

export async function getNotificationPermissionState(): Promise<NotificationPermissionState> {
  await ensureIdentificationNotificationChannel();
  const status = await Notifications.getPermissionsAsync();
  return toPermissionState(status);
}

export async function requestNotificationPermission(): Promise<NotificationPermissionState> {
  await ensureIdentificationNotificationChannel();
  const status = await Notifications.requestPermissionsAsync({
    android: {},
    ios: {
      allowAlert: true,
      allowBadge: true,
      allowSound: true,
    },
  });
  return toPermissionState(status);
}
