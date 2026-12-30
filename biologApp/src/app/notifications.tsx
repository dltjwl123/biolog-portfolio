import { ApiError } from "@/api/client";
import { router, useFocusEffect } from "expo-router";
import { SymbolView } from "expo-symbols";
import { useCallback, useEffect, useRef, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  AppState,
  Linking,
  FlatList,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import {
  fetchNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  type NotificationResponse,
} from "@/api/notifications";
import { AuthenticationGuard } from "@/features/auth/components/AuthenticationGuard";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import {
  getNotificationPermissionState,
  requestNotificationPermission,
  type NotificationPermissionState,
} from "@/features/notifications/services/notificationPermissions";
import { getPushRegistrationErrorMessage, registerCurrentPushToken } from "@/features/notifications/services/pushTokenRegistration";
import { formatLocalDateTime } from "@/utils/dateTime";

interface NotificationPermissionCardProps {
  error: string | null;
  isUpdating: boolean;
  onOpenSettings: () => void;
  onRequestPermission: () => void;
  permissionState: NotificationPermissionState;
}

function NotificationPermissionCard({
  error,
  isUpdating,
  onOpenSettings,
  onRequestPermission,
  permissionState,
}: NotificationPermissionCardProps): React.JSX.Element {
  const isBlocked: boolean = permissionState === "blocked";
  const isEnabled: boolean = permissionState === "enabled";
  return (
    <View accessibilityRole="summary" style={styles.permissionCard}>
      <View style={styles.permissionIconBox}>
        <SymbolView
          name={{ ios: "bell.badge.fill", android: "notifications", web: "notifications" }}
          size={24}
          tintColor="#287A3F"
        />
      </View>
      <Text style={styles.permissionTitle}>
        {isEnabled ? "알림을 켜지 못했어요" : isBlocked ? "휴대폰 설정에서 알림을 켜주세요" : "새 커뮤니티 의견을 바로 알려드릴게요"}
      </Text>
      <Text style={styles.permissionDescription}>
        {isEnabled
          ? "아래 버튼을 눌러 다시 시도해주세요."
          : isBlocked
          ? "휴대폰 설정에서 초록담 알림을 허용해주세요."
          : "다른 탐험가가 내 관찰에 커뮤니티 의견을 남기면 놓치지 않도록 알려드려요."}
      </Text>
      {error ? <Text accessibilityRole="alert" style={styles.permissionError}>{error}</Text> : null}
      <Pressable
        accessibilityRole="button"
        disabled={isUpdating}
        onPress={isBlocked ? onOpenSettings : onRequestPermission}
        style={({ pressed }) => [
          styles.permissionButton,
          isUpdating ? styles.permissionButtonDisabled : null,
          pressed ? styles.pressed : null,
        ]}
      >
        {isUpdating ? (
          <ActivityIndicator color="#FFFFFF" size="small" />
        ) : (
          <Text style={styles.permissionButtonText}>
            {isEnabled ? "다시 시도" : isBlocked ? "휴대폰 설정에서 허용하기" : "알림 받기"}
          </Text>
        )}
      </Pressable>
    </View>
  );
}

function NotificationCard({
  notification,
  onPress,
}: {
  notification: NotificationResponse;
  onPress: () => void;
}): React.JSX.Element {
  const isUnread: boolean = notification.readAt === null;
  return (
    <Pressable
      accessibilityLabel={`${isUnread ? "읽지 않은 알림, " : ""}${notification.actorNickname}님이 ${notification.opinionSpeciesName}(으)로 커뮤니티 의견을 남겼습니다.`}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.card,
        isUnread ? styles.unreadCard : null,
        pressed ? styles.pressed : null,
      ]}
    >
      <View style={[styles.iconBox, isUnread ? styles.unreadIconBox : null]}>
        <SymbolView
          name={{ ios: "leaf.fill", android: "eco", web: "eco" }}
          size={22}
          tintColor="#287A3F"
        />
      </View>
      <View style={styles.cardContent}>
        <Text style={styles.message}>
          <Text style={styles.actor}>{notification.actorNickname}</Text>님이 내
          관찰에 <Text style={styles.species}>{notification.opinionSpeciesName}</Text>
          (으)로 커뮤니티 의견을 남겼어요.
        </Text>
        <Text numberOfLines={1} style={styles.observationName}>
          {notification.observationDeleted || notification.observationId === null
            ? "삭제된 관찰"
            : `${notification.observationSpeciesName} 관찰`}
          {notification.opinionDeleted || notification.opinionId === null ? " · 삭제된 커뮤니티 의견" : ""}
        </Text>
        <Text style={styles.createdAt}>
          {formatLocalDateTime(notification.createdAt)}
        </Text>
      </View>
      {isUnread ? <View accessibilityLabel="읽지 않음" style={styles.unreadDot} /> : null}
    </Pressable>
  );
}

export default function NotificationsScreen(): React.JSX.Element | null {
  const insets = useSafeAreaInsets();
  const { accessToken, isAuthenticated } = useAuth();
  const requestVersionRef = useRef<number>(0);
  const loadingMoreRef = useRef<boolean>(false);
  const markingAllReadRef = useRef<boolean>(false);
  const readingNotificationIdsRef = useRef<Set<string>>(new Set<string>());
  const isFocusedRef = useRef<boolean>(false);
  const [isMarkingAllRead, setIsMarkingAllRead] = useState<boolean>(false);
  const [unreadCount, setUnreadCount] = useState<number>(0);
  const [notifications, setNotifications] = useState<NotificationResponse[]>([]);
  const [nextCursor, setNextCursor] = useState<string | null>(null);
  const [isInitialLoading, setIsInitialLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [isLoadingMore, setIsLoadingMore] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [permissionState, setPermissionState] =
    useState<NotificationPermissionState | null>(null);
  const [isPermissionUpdating, setIsPermissionUpdating] =
    useState<boolean>(false);
  const [permissionError, setPermissionError] = useState<string | null>(null);

  const permissionRequestVersionRef = useRef<number>(0);

  const loadNotificationPermission = useCallback(async (): Promise<void> => {
    const version: number = ++permissionRequestVersionRef.current;
    setIsPermissionUpdating(true);
    try {
      const state: NotificationPermissionState = await getNotificationPermissionState();
      if (version !== permissionRequestVersionRef.current) return;
      setPermissionState(state);
      setPermissionError(null);
      if (state === "enabled" && accessToken) {
        try {
          await registerCurrentPushToken(accessToken);
        } catch (registrationError: unknown) {
          if (version === permissionRequestVersionRef.current) {
            setPermissionError(getPushRegistrationErrorMessage(registrationError));
          }
        }
      }
    } catch {
      if (version === permissionRequestVersionRef.current) {
        setPermissionError("알림 권한 상태를 확인하지 못했습니다.");
      }
    } finally {
      if (version === permissionRequestVersionRef.current) setIsPermissionUpdating(false);
    }
  }, [accessToken]);

  const loadInitial = useCallback(
    async (refreshing: boolean, afterMarkAllRead: boolean = false): Promise<void> => {
      if (markingAllReadRef.current && !afterMarkAllRead) {
        return;
      }
      if (!accessToken) {
        setIsInitialLoading(false);
        return;
      }
      const requestVersion: number = ++requestVersionRef.current;
      loadingMoreRef.current = false;
      setIsLoadingMore(false);
      setError(null);
      if (refreshing) {
        setIsRefreshing(true);
      } else {
        setIsInitialLoading(true);
      }
      try {
        const response = await fetchNotifications(accessToken);
        if (requestVersion === requestVersionRef.current) {
          setNotifications(response.notifications);
          setNextCursor(response.nextCursor);
          setUnreadCount(response.unreadCount);
        }
      } catch (requestError: unknown) {
        if (requestVersion === requestVersionRef.current) {
          setError(
            requestError instanceof ApiError
              ? requestError.message
              : "알림을 불러오지 못했습니다.",
          );
        }
      } finally {
        if (requestVersion === requestVersionRef.current) {
          setIsInitialLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [accessToken],
  );

  const loadMore = async (): Promise<void> => {
    if (!accessToken || !nextCursor || isInitialLoading || isRefreshing || loadingMoreRef.current || markingAllReadRef.current) {
      return;
    }
    const requestVersion: number = requestVersionRef.current;
    loadingMoreRef.current = true;
    setIsLoadingMore(true);
    try {
      const response = await fetchNotifications(accessToken, nextCursor);
      if (requestVersion === requestVersionRef.current) {
        setNotifications((current: NotificationResponse[]) => [
          ...current,
          ...response.notifications,
        ]);
        setNextCursor(response.nextCursor);
        setUnreadCount(response.unreadCount);
      }
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : "다음 알림을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        loadingMoreRef.current = false;
        setIsLoadingMore(false);
      }
    }
  };

  useFocusEffect(
    useCallback((): (() => void) => {
      isFocusedRef.current = true;
      void loadInitial(false);
      void loadNotificationPermission();
      return (): void => {
        isFocusedRef.current = false;
        permissionRequestVersionRef.current += 1;
        requestVersionRef.current += 1;
      };
    }, [loadInitial, loadNotificationPermission]),
  );

  useEffect((): (() => void) => {
    const subscription = AppState.addEventListener(
      "change",
      (nextState: string): void => {
        if (nextState === "active" && isFocusedRef.current) {
          void loadNotificationPermission();
        }
      },
    );
    return (): void => {
      subscription.remove();
    };
  }, [loadNotificationPermission]);

  const handleRequestPermission = async (): Promise<void> => {
    if (isPermissionUpdating) {
      return;
    }
    const version: number = ++permissionRequestVersionRef.current;
    setIsPermissionUpdating(true);
    setPermissionError(null);
    try {
      const state: NotificationPermissionState =
        permissionState === "enabled"
          ? await getNotificationPermissionState()
          : await requestNotificationPermission();
      if (version !== permissionRequestVersionRef.current) return;
      setPermissionState(state);
      if (state === "enabled" && accessToken) {
        try {
          await registerCurrentPushToken(accessToken);
        } catch (registrationError: unknown) {
          if (version === permissionRequestVersionRef.current) {
            setPermissionError(getPushRegistrationErrorMessage(registrationError));
          }
        }
      }
    } catch {
      if (version === permissionRequestVersionRef.current) {
        setPermissionError("알림 권한을 요청하지 못했습니다. 잠시 후 다시 시도해주세요.");
      }
    } finally {
      if (version === permissionRequestVersionRef.current) setIsPermissionUpdating(false);
    }
  };

  const handleOpenSettings = async (): Promise<void> => {
    setPermissionError(null);
    try {
      await Linking.openSettings();
    } catch {
      setPermissionError("휴대폰 설정을 열지 못했습니다.");
    }
  };

  const handleMarkAllRead = async (): Promise<void> => {
    if (!accessToken || markingAllReadRef.current || isInitialLoading || isRefreshing || unreadCount === 0) {
      return;
    }
    markingAllReadRef.current = true;
    setIsMarkingAllRead(true);
    const requestVersion: number = ++requestVersionRef.current;
    let activeRequestVersion: number = requestVersion;
    loadingMoreRef.current = false;
    setIsLoadingMore(false);
    setError(null);
    try {
      await markAllNotificationsRead(accessToken);
      if (requestVersion === requestVersionRef.current) {
        const readAt: string = new Date().toISOString();
        setNotifications((current: NotificationResponse[]): NotificationResponse[] =>
          current.map((item: NotificationResponse): NotificationResponse =>
            item.readAt === null ? { ...item, readAt } : item,
          ),
        );
        setUnreadCount(0);
        activeRequestVersion = requestVersion + 1;
        await loadInitial(true, true);
      }
    } catch (readError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(readError instanceof ApiError
          ? readError.message
          : "알림을 모두 읽음 처리하지 못했습니다.");
      }
    } finally {
      markingAllReadRef.current = false;
      setIsMarkingAllRead(false);
      if (isFocusedRef.current && requestVersionRef.current !== activeRequestVersion) {
        void loadInitial(false);
      }
    }
  };

  const handleNotificationPress = async (
    notification: NotificationResponse,
  ): Promise<void> => {
    if (!accessToken || markingAllReadRef.current || readingNotificationIdsRef.current.has(notification.notificationId)) {
      return;
    }
    readingNotificationIdsRef.current.add(notification.notificationId);
    const requestVersion: number = requestVersionRef.current;
    setError(null);
    try {
      const readNotification: NotificationResponse =
        await markNotificationRead(accessToken, notification.notificationId);
      if (requestVersion !== requestVersionRef.current) {
        return;
      }
      setNotifications((current: NotificationResponse[]) =>
        current.map((item: NotificationResponse): NotificationResponse =>
          item.notificationId === readNotification.notificationId
            ? readNotification
            : item,
        ),
      );
      if (notification.readAt === null) {
        setUnreadCount((current: number): number => Math.max(0, current - 1));
      }
      if (readNotification.observationDeleted || readNotification.opinionDeleted
          || !readNotification.observationId || !readNotification.opinionId) {
        Alert.alert("삭제된 자료입니다", "이 알림의 관찰 또는 커뮤니티 의견이 삭제되었습니다.");
      } else {
        router.push({
          pathname: "/observations/[observationId]",
          params: {
            observationId: readNotification.observationId,
            opinionId: readNotification.opinionId,
          },
        });
      }
    } catch (readError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(
          readError instanceof ApiError
            ? readError.message
            : "알림을 읽음 처리하지 못했습니다.",
        );
      }
    } finally {
      readingNotificationIdsRef.current.delete(notification.notificationId);
    }
  };

  if (!isAuthenticated) {
    return <AuthenticationGuard returnTo="notifications" />;
  }

  if (isInitialLoading && notifications.length === 0) {
    return (
      <View style={styles.centeredState}>
        <ActivityIndicator color="#287A3F" size="large" />
        <Text style={styles.stateDescription}>새 소식을 확인하고 있어요.</Text>
      </View>
    );
  }

  return (
    <View style={styles.container}>
      <View style={[styles.header, { paddingTop: insets.top, height: 56 + insets.top }]}>
        <Pressable
          accessibilityLabel="이전 화면으로 돌아가기"
          accessibilityRole="button"
          onPress={() => router.back()}
          style={styles.backButton}
        >
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text style={styles.headerTitle}>알림</Text>
        <Pressable
          accessibilityLabel="알림 모두 읽음 처리"
          accessibilityRole="button"
          accessibilityState={{ disabled: isMarkingAllRead || isInitialLoading || isRefreshing || unreadCount === 0, busy: isMarkingAllRead }}
          disabled={isMarkingAllRead || isInitialLoading || isRefreshing || unreadCount === 0}
          onPress={() => void handleMarkAllRead()}
          style={({ pressed }) => [
            styles.readAllButton,
            isMarkingAllRead || isInitialLoading || isRefreshing || unreadCount === 0
              ? styles.permissionButtonDisabled : null,
            pressed ? styles.pressed : null,
          ]}
        >
          {isMarkingAllRead ? <ActivityIndicator color="#287A3F" size="small" /> : (
            <Text style={styles.readAllButtonText}>모두 읽음</Text>
          )}
        </Pressable>
      </View>
      <FlatList
        contentContainerStyle={[
          styles.listContent,
          notifications.length === 0 ? styles.emptyListContent : null,
          { paddingBottom: 32 + insets.bottom },
        ]}
        data={notifications}
        keyExtractor={(item: NotificationResponse): string => item.notificationId}
        ListHeaderComponent={
          permissionState && (permissionState !== "enabled" || permissionError) ? (
            <NotificationPermissionCard
              error={permissionError}
              isUpdating={isPermissionUpdating}
              onOpenSettings={() => void handleOpenSettings()}
              onRequestPermission={() => void handleRequestPermission()}
              permissionState={permissionState}
            />
          ) : permissionError ? (
            <Text accessibilityRole="alert" style={styles.permissionStatusError}>
              {permissionError}
            </Text>
          ) : null
        }
        ListEmptyComponent={
          error ? (
            <View style={styles.emptyState}>
              <Text style={styles.stateTitle}>알림을 불러오지 못했어요</Text>
              <Text style={styles.stateDescription}>{error}</Text>
              <Pressable
                onPress={() => void loadInitial(false)}
                style={styles.retryButton}
              >
                <Text style={styles.retryButtonText}>다시 시도</Text>
              </Pressable>
            </View>
          ) : (
            <View style={styles.emptyState}>
              <Text style={styles.emptyIcon}>🔔</Text>
              <Text style={styles.stateTitle}>아직 알림이 없어요</Text>
              <Text style={styles.stateDescription}>
                다른 탐험가가 내 관찰에 커뮤니티 의견을 남기면 알려드릴게요.
              </Text>
            </View>
          )
        }
        ListFooterComponent={
          isLoadingMore ? (
            <ActivityIndicator color="#287A3F" style={styles.footerLoader} />
          ) : error && notifications.length > 0 ? (
            <Text style={styles.inlineError}>{error}</Text>
          ) : null
        }
        onEndReached={() => void loadMore()}
        onEndReachedThreshold={0.4}
        onRefresh={() => void loadInitial(true)}
        refreshing={isRefreshing}
        renderItem={({ item }: { item: NotificationResponse }) => (
          <NotificationCard
            notification={item}
            onPress={() => void handleNotificationPress(item)}
          />
        )}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#F3F6F3" },
  centeredState: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: 12,
    backgroundColor: "#F3F6F3",
  },
  header: {
    flexDirection: "row",
    alignItems: "center",
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: "#DCE5DD",
    backgroundColor: "#FFFFFF",
  },
  backButton: { width: 56, height: 56, alignItems: "center", justifyContent: "center" },
  backButtonText: { color: "#18351F", fontSize: 38, lineHeight: 42 },
  readAllButton: { minWidth: 80, minHeight: 56, paddingHorizontal: 12, alignItems: "center", justifyContent: "center" },
  readAllButtonText: { color: "#287A3F", fontSize: 13, fontWeight: "700" },
  headerTitle: {
    flex: 1,
    color: "#18351F",
    fontSize: 18,
    fontWeight: "800",
    textAlign: "center",
  },
  listContent: { gap: 10, padding: 16 },
  emptyListContent: { flexGrow: 1 },
  card: {
    minHeight: 118,
    flexDirection: "row",
    alignItems: "center",
    gap: 12,
    borderWidth: 1,
    borderColor: "#E0E7E1",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
    padding: 15,
  },
  unreadCard: { borderColor: "#B8D8C0", backgroundColor: "#F5FBF6" },
  pressed: { opacity: 0.65 },
  iconBox: {
    width: 44,
    height: 44,
    alignItems: "center",
    justifyContent: "center",
    borderRadius: 14,
    backgroundColor: "#EDF2ED",
  },
  unreadIconBox: { backgroundColor: "#DDF2E3" },
  cardContent: { flex: 1, gap: 5 },
  message: { color: "#334038", fontSize: 14, lineHeight: 20 },
  actor: { color: "#18351F", fontWeight: "800" },
  species: { color: "#287A3F", fontWeight: "800" },
  observationName: { color: "#69766C", fontSize: 12 },
  createdAt: { color: "#89938B", fontSize: 11 },
  unreadDot: { width: 8, height: 8, borderRadius: 4, backgroundColor: "#D9433C" },
  emptyState: { flex: 1, alignItems: "center", justifyContent: "center", gap: 8 },
  emptyIcon: { fontSize: 46 },
  stateTitle: { color: "#18351F", fontSize: 20, fontWeight: "800" },
  stateDescription: {
    color: "#66736A",
    fontSize: 14,
    lineHeight: 21,
    textAlign: "center",
  },
  retryButton: {
    marginTop: 8,
    borderRadius: 12,
    backgroundColor: "#287A3F",
    paddingHorizontal: 20,
    paddingVertical: 12,
  },
  retryButtonText: { color: "#FFFFFF", fontWeight: "800" },
  footerLoader: { paddingVertical: 18 },
  inlineError: { color: "#A53A32", fontSize: 13, textAlign: "center" },
  permissionCard: {
    alignItems: "center",
    gap: 8,
    marginBottom: 10,
    borderWidth: 1,
    borderColor: "#B8D8C0",
    borderRadius: 18,
    backgroundColor: "#F5FBF6",
    padding: 20,
  },
  permissionIconBox: {
    width: 48,
    height: 48,
    alignItems: "center",
    justifyContent: "center",
    marginBottom: 2,
    borderRadius: 16,
    backgroundColor: "#DDF2E3",
  },
  permissionTitle: {
    color: "#18351F",
    fontSize: 17,
    fontWeight: "800",
    textAlign: "center",
  },
  permissionDescription: {
    color: "#66736A",
    fontSize: 13,
    lineHeight: 20,
    textAlign: "center",
  },
  permissionError: {
    color: "#A53A32",
    fontSize: 12,
    lineHeight: 18,
    textAlign: "center",
  },
  permissionButton: {
    minWidth: 180,
    minHeight: 44,
    alignItems: "center",
    justifyContent: "center",
    marginTop: 4,
    borderRadius: 12,
    backgroundColor: "#287A3F",
    paddingHorizontal: 18,
  },
  permissionButtonDisabled: { opacity: 0.55 },
  permissionButtonText: { color: "#FFFFFF", fontSize: 14, fontWeight: "800" },
  permissionStatusError: {
    marginBottom: 10,
    color: "#A53A32",
    fontSize: 12,
    textAlign: "center",
  },
});
