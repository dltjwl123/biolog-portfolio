import { ApiError } from "@/api/client";
import { router, useFocusEffect } from "expo-router";
import { useCallback, useRef, useState } from "react";
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";

import {
  fetchUserActivityPreview,
  type UserActivityPreviewResponse,
} from "@/api/observations";
import {
  OPTIONAL_AUTHENTICATION_APIS,
  useApiClient,
} from "@/api/useApiClient";
import {
  CollectionActivityItem,
  IdentificationOpinionActivityItem,
} from "@/features/profile/components/ProfileActivityItems";
import { useAuth } from "@/features/auth/contexts/AuthContext";

interface ProfileActivitySectionProps {
  isOwner: boolean;
  isPrivate: boolean;
  userId: number;
}

export function ProfileActivitySection({
  isOwner,
  isPrivate,
  userId,
}: ProfileActivitySectionProps): React.JSX.Element {
  const { accessToken } = useAuth();
  const { requestOptionalAuth } = useApiClient();
  const requestVersionRef = useRef<number>(0);
  const [data, setData] = useState<UserActivityPreviewResponse | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(!isPrivate);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async (): Promise<void> => {
    if (isPrivate) {
      setData(null);
      setIsLoading(false);
      setError(null);
      return;
    }
    if (isOwner && !accessToken) {
      setIsLoading(false);
      return;
    }
    const requestVersion = ++requestVersionRef.current;
    setIsLoading(true);
    setError(null);
    try {
      const response: UserActivityPreviewResponse = isOwner
        ? await fetchUserActivityPreview(accessToken ?? undefined, userId)
        : await requestOptionalAuth(
            OPTIONAL_AUTHENTICATION_APIS.userActivityPreview,
            (optionalAccessToken) =>
              fetchUserActivityPreview(optionalAccessToken, userId),
          );
      if (requestVersion === requestVersionRef.current) {
        setData(response);
      }
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : "활동 내역을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsLoading(false);
      }
    }
  }, [accessToken, isOwner, isPrivate, requestOptionalAuth, userId]);

  useFocusEffect(
    useCallback((): (() => void) => {
      void load();
      return (): void => {
        requestVersionRef.current += 1;
      };
    }, [load]),
  );

  const invisibleObservationCount: number = data?.invisibleObservationCount ?? 0;

  return (
    <View style={styles.section}>
      <Text style={styles.sectionTitle}>활동 내역</Text>
      {isPrivate ? (
        <View style={styles.privateCard}>
          <Text style={styles.privateText}>비공개</Text>
        </View>
      ) : isLoading && data === null ? (
        <View style={styles.loadingCard}>
          <ActivityIndicator color="#287A3F" />
        </View>
      ) : error && data === null ? (
        <View style={styles.errorCard}>
          <Text style={styles.errorText}>{error}</Text>
          <Pressable onPress={() => void load()} style={styles.retryButton}>
            <Text style={styles.retryText}>다시 시도</Text>
          </Pressable>
        </View>
      ) : data ? (
        <>
          <View style={styles.activityCard}>
            <View style={styles.cardHeader}>
              <Text style={styles.cardTitle}>도감</Text>
              <View style={styles.collectionSummary}>
                {isOwner && invisibleObservationCount > 0 ? (
                  <View style={styles.invisibleBadge}>
                    <Text style={styles.invisibleBadgeText}>
                      비공개 {invisibleObservationCount}회
                    </Text>
                  </View>
                ) : null}
                <Text style={styles.summaryText}>
                  {data.speciesCount}종 · {data.observationCount}회 관찰
                </Text>
              </View>
            </View>
            {data.collectionEntries.length === 0 ? (
              <Text style={styles.emptyText}>아직 등록된 관찰 기록이 없습니다.</Text>
            ) : (
              data.collectionEntries.map((entry) => (
                <CollectionActivityItem
                  entry={entry}
                  key={entry.scientificName}
                  onPress={() =>
                    router.push({
                      pathname: "/species/[scientificName]",
                      params: {
                        scientificName: entry.scientificName,
                        userId: String(userId),
                      },
                    })
                  }
                />
              ))
            )}
            <Pressable
              accessibilityRole="button"
              onPress={() =>
                router.push({
                  pathname: "/users/[userId]/collection",
                  params: { userId: String(userId) },
                })
              }
              style={({ pressed }) => [
                styles.detailButton,
                pressed ? styles.pressed : null,
              ]}
            >
              <Text style={styles.detailButtonText}>자세히 보기</Text>
            </Pressable>
          </View>

          <View style={styles.activityCard}>
            <View style={styles.cardHeader}>
              <Text style={styles.cardTitle}>커뮤니티 의견</Text>
              <Text style={styles.summaryText}>
                총 {data.identificationOpinionCount}건
              </Text>
            </View>
            {data.identificationOpinions.length === 0 ? (
              <Text style={styles.emptyText}>아직 등록된 커뮤니티 의견이 없습니다.</Text>
            ) : (
              data.identificationOpinions.map((entry) => (
                <IdentificationOpinionActivityItem
                  entry={entry}
                  key={entry.opinionId}
                  onPress={() =>
                    router.push({
                      pathname: "/observations/[observationId]",
                      params: {
                        observationId: entry.observationId,
                        opinionId: entry.opinionId,
                      },
                    })
                  }
                />
              ))
            )}
            <Pressable
              accessibilityRole="button"
              onPress={() =>
                router.push({
                  pathname: "/users/[userId]/identification-opinions",
                  params: { userId: String(userId) },
                })
              }
              style={({ pressed }) => [
                styles.detailButton,
                pressed ? styles.pressed : null,
              ]}
            >
              <Text style={styles.detailButtonText}>자세히 보기</Text>
            </Pressable>
          </View>
          {error ? <Text style={styles.refreshError}>{error}</Text> : null}
        </>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  section: { width: "100%", gap: 12, marginTop: 28 },
  sectionTitle: { color: "#18351F", fontSize: 22, fontWeight: "800" },
  activityCard: {
    overflow: "hidden",
    padding: 16,
    borderWidth: 1,
    borderColor: "#DCE7DE",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
  },
  cardHeader: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: 12,
  },
  cardTitle: { color: "#23442B", fontSize: 17, fontWeight: "800" },
  summaryText: { color: "#718077", fontSize: 11, fontWeight: "700" },
  collectionSummary: { alignItems: "flex-end", gap: 5 },
  invisibleBadge: {
    borderRadius: 10,
    paddingHorizontal: 8,
    paddingVertical: 4,
    backgroundColor: "#C9CECA",
  },
  invisibleBadgeText: { color: "#505852", fontSize: 10, fontWeight: "800" },
  emptyText: { paddingVertical: 22, color: "#849087", fontSize: 13, textAlign: "center" },
  detailButton: {
    alignItems: "center",
    marginTop: 8,
    paddingVertical: 10,
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopColor: "#E1E9E2",
  },
  detailButtonText: { color: "#287A3F", fontSize: 13, fontWeight: "800" },
  privateCard: {
    padding: 20,
    borderWidth: 1,
    borderColor: "#E0E7E1",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
  },
  privateText: { color: "#98A19A", fontSize: 15, lineHeight: 23 },
  loadingCard: {
    minHeight: 120,
    alignItems: "center",
    justifyContent: "center",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
  },
  errorCard: {
    alignItems: "center",
    gap: 10,
    padding: 20,
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
  },
  errorText: { color: "#A53A32", fontSize: 12, textAlign: "center" },
  retryButton: { paddingHorizontal: 14, paddingVertical: 8 },
  retryText: { color: "#287A3F", fontSize: 13, fontWeight: "800" },
  refreshError: { color: "#A53A32", fontSize: 11, textAlign: "center" },
  pressed: { opacity: 0.6 },
});
