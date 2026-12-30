import * as Notifications from "expo-notifications";
import { useRootNavigationState, useRouter } from "expo-router";
import { useCallback, useEffect, useRef } from "react";
import { Alert, AppState, Platform } from "react-native";

import { markNotificationRead } from "@/api/notifications";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import {
  getPushRegistrationErrorMessage,
  registerCurrentPushToken,
  synchronizeCurrentPushToken,
} from "@/features/notifications/services/pushTokenRegistration";

const UUID_PATTERN =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

interface NotificationNavigationTarget {
  notificationId: string;
  responseKey: string;
}

if (Platform.OS === "android" || Platform.OS === "ios") {
  Notifications.setNotificationHandler({
    handleNotification: async (): Promise<Notifications.NotificationBehavior> => ({
      shouldShowBanner: true,
      shouldShowList: true,
      shouldPlaySound: true,
      shouldSetBadge: false,
    }),
  });
}

export function PushNotificationManager(): null {
  const { accessToken } = useAuth();
  const router = useRouter();
  const rootNavigationState = useRootNavigationState();
  const handledResponseKeysRef = useRef<Set<string>>(new Set());
  const pendingTargetRef = useRef<NotificationNavigationTarget | null>(null);
  const navigationVersionRef = useRef<number>(0);

  useEffect(() => (): void => {
    navigationVersionRef.current += 1;
  }, [accessToken]);

  const navigateToTarget = useCallback(
    async (target: NotificationNavigationTarget): Promise<void> => {
      if (!accessToken || !rootNavigationState?.key) {
        pendingTargetRef.current = target;
        return;
      }
      const version: number = navigationVersionRef.current;
      try {
        const notification = await markNotificationRead(accessToken, target.notificationId);
        if (version !== navigationVersionRef.current) return;
        if (notification.observationDeleted || notification.opinionDeleted
            || !notification.observationId || !notification.opinionId) {
          Alert.alert("삭제된 자료입니다", "이 알림의 관찰 또는 커뮤니티 의견이 삭제되었습니다.");
          return;
        }
        router.push({
          pathname: "/observations/[observationId]",
          params: { observationId: notification.observationId, opinionId: notification.opinionId },
        });
      } catch {
        handledResponseKeysRef.current.delete(target.responseKey);
        if (version === navigationVersionRef.current) {
          Alert.alert("알림 확인 실패", "자료 상태를 확인하지 못했습니다. 알림 목록에서 다시 눌러 주세요.");
        }
      }
    },
    [accessToken, rootNavigationState?.key, router],
  );

  const handleResponse = useCallback(
    (response: Notifications.NotificationResponse): void => {
      const responseKey = `${response.notification.request.identifier}:${response.actionIdentifier}`;
      if (handledResponseKeysRef.current.has(responseKey)) {
        return;
      }
      const data = response.notification.request.content.data;
      if (!data) {
        return;
      }
      const notificationId = data.notificationId;
      if (
        data.type !== "IDENTIFICATION_OPINION" ||
        typeof notificationId !== "string" ||
        !UUID_PATTERN.test(notificationId)
      ) {
        return;
      }
      handledResponseKeysRef.current.add(responseKey);

      const target: NotificationNavigationTarget = {
        notificationId,
        responseKey,
      };
      void navigateToTarget(target);
    },
    [navigateToTarget],
  );

  useEffect((): void => {
    if (!accessToken || !rootNavigationState?.key || !pendingTargetRef.current) {
      return;
    }
    const target: NotificationNavigationTarget = pendingTargetRef.current;
    pendingTargetRef.current = null;
    void navigateToTarget(target);
  }, [accessToken, navigateToTarget, rootNavigationState?.key]);

  useEffect((): (() => void) | void => {
    if (Platform.OS !== "android" && Platform.OS !== "ios") {
      return;
    }

    const responseSubscription =
      Notifications.addNotificationResponseReceivedListener(handleResponse);
    const lastResponse = Notifications.getLastNotificationResponse();
    if (lastResponse) {
      Notifications.clearLastNotificationResponse();
      handleResponse(lastResponse);
    }
    return (): void => {
      responseSubscription.remove();
    };
  }, [handleResponse]);

  useEffect((): (() => void) | void => {
    if (
      !accessToken ||
      (Platform.OS !== "android" && Platform.OS !== "ios")
    ) {
      return;
    }

    const reportRegistrationFailure = (error: unknown): void => {
      // Do not log native/HTTP errors: their messages may contain device tokens.
      console.log("[Push registration]", getPushRegistrationErrorMessage(error));
    };
    const synchronize = (): void => {
      void synchronizeCurrentPushToken(accessToken).catch(reportRegistrationFailure);
    };
    synchronize();

    const appStateSubscription = AppState.addEventListener(
      "change",
      (nextState: string): void => {
        if (nextState === "active") {
          synchronize();
        }
      },
    );
    const tokenSubscription = Notifications.addPushTokenListener(
      (devicePushToken: Notifications.DevicePushToken): void => {
        void registerCurrentPushToken(accessToken, devicePushToken).catch(
          reportRegistrationFailure,
        );
      },
    );
    return (): void => {
      appStateSubscription.remove();
      tokenSubscription.remove();
    };
  }, [accessToken]);

  return null;
}
