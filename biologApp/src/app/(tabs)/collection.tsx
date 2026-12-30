import { router, useFocusEffect } from "expo-router";
import { useCallback, useRef, useState } from "react";
import {
  ActivityIndicator,
  FlatList,
  Image,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";

import {
  fetchObservationCollection,
  type ObservationCollectionEntryResponse,
  type ObservationCollectionResponse,
} from "@/api/observations";
import {
  fetchChallenges,
  type ChallengeProgressResponse,
} from "@/api/challenges";
import { ApiError } from "@/api/client";
import { shouldShowScientificName } from "@/domain/speciesName";
import { AuthenticationGuard } from "@/features/auth/components/AuthenticationGuard";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { formatLocalDate } from "@/utils/dateTime";

function mergeCollectionEntries(
  current: ObservationCollectionEntryResponse[],
  incoming: ObservationCollectionEntryResponse[],
): ObservationCollectionEntryResponse[] {
  const seen = new Set<string>();
  return [...current, ...incoming].filter(
    (entry: ObservationCollectionEntryResponse): boolean => {
      const key: string = entry.scientificName.trim().toLowerCase();
      if (seen.has(key)) {
        return false;
      }
      seen.add(key);
      return true;
    },
  );
}

interface CollectionCardProps {
  entry: ObservationCollectionEntryResponse;
  onPress: () => void;
}

function CollectionCard({ entry, onPress }: CollectionCardProps): React.JSX.Element {
  const hasInvisibleObservations: boolean = entry.invisibleObservationCount > 0;

  return (
    <Pressable
      accessibilityLabel={`${entry.speciesName} 도감 상세 보기${
        hasInvisibleObservations
          ? `, 비공개 관찰 ${entry.invisibleObservationCount}회 포함`
          : ""
      }`}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.card,
        pressed ? styles.cardPressed : null,
      ]}
    >
      {entry.representativeImageUrl ? (
        <Image
          accessibilityLabel={`${entry.speciesName} 대표 사진`}
          source={{ uri: entry.representativeImageUrl }}
          style={styles.cardImage}
        />
      ) : (
        <View style={[styles.cardImage, styles.imagePlaceholder]}>
          <Text style={styles.imagePlaceholderIcon}>🌿</Text>
        </View>
      )}
      <View style={styles.cardContent}>
        <View style={styles.cardTitleRow}>
          <Text numberOfLines={1} style={styles.speciesName}>
            {entry.speciesName}
          </Text>
          <View style={styles.countBadge}>
            <Text style={styles.countBadgeText}>{entry.observationCount}회</Text>
          </View>
        </View>
        {shouldShowScientificName(entry) ? (
          <Text numberOfLines={1} style={styles.scientificName}>
            {entry.scientificName}
          </Text>
        ) : null}
        <Text style={styles.discoveryDate}>
          첫 발견 {formatLocalDate(entry.firstObservedAt)}
        </Text>
        {hasInvisibleObservations ? (
          <View style={styles.invisibleBadge}>
            <Text style={styles.invisibleBadgeText}>
              비공개 관찰 {entry.invisibleObservationCount}회 포함
            </Text>
          </View>
        ) : null}
      </View>
    </Pressable>
  );
}

export default function CollectionScreen(): React.JSX.Element {
  const {
    accessToken,
    invalidateSession,
    isAuthenticated,
    isLoading: isAuthLoading,
    user,
  } = useAuth();
  const requestVersionRef = useRef<number>(0);
  const challengeRequestVersionRef = useRef<number>(0);
  const loadingMoreRef = useRef<boolean>(false);
  const failedLoadMoreCursorRef = useRef<string | null>(null);
  const [collection, setCollection] =
    useState<ObservationCollectionResponse | null>(null);
  const [challengeProgress, setChallengeProgress] =
    useState<ChallengeProgressResponse | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isLoadingMore, setIsLoadingMore] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const nextCursor: string | null = collection?.nextCursor ?? null;

  const loadCollection = useCallback(async (): Promise<void> => {
    if (!accessToken || !user) {
      setIsLoading(false);
      return;
    }

    const requestVersion = ++requestVersionRef.current;
    loadingMoreRef.current = false;
    failedLoadMoreCursorRef.current = null;
    setIsLoadingMore(false);
    setLoadMoreError(null);
    setIsLoading(true);
    setError(null);
    try {
      const response = await fetchObservationCollection(accessToken, user.id);
      if (requestVersion === requestVersionRef.current) {
        setCollection(response);
      }
    } catch (requestError: unknown) {
      if (requestVersion !== requestVersionRef.current) {
        return;
      }
      if (
        requestError instanceof ApiError &&
        requestError.status === 401
      ) {
        await invalidateSession(accessToken);
        return;
      }
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : "도감을 불러오지 못했습니다.",
      );
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsLoading(false);
      }
    }
  }, [accessToken, invalidateSession, user]);

  const loadNextPage = useCallback(async (
    manualRetry: boolean = false,
  ): Promise<void> => {
    if (
      !accessToken ||
      !user ||
      !nextCursor ||
      loadingMoreRef.current ||
      (!manualRetry && failedLoadMoreCursorRef.current === nextCursor)
    ) {
      return;
    }

    const requestVersion: number = requestVersionRef.current;
    const cursor: string = nextCursor;
    loadingMoreRef.current = true;
    setIsLoadingMore(true);
    setLoadMoreError(null);
    try {
      const response: ObservationCollectionResponse =
        await fetchObservationCollection(accessToken, user.id, cursor);
      if (requestVersion === requestVersionRef.current) {
        failedLoadMoreCursorRef.current = null;
        setCollection((current: ObservationCollectionResponse | null) =>
          current === null
            ? response
            : {
                ...response,
                entries: mergeCollectionEntries(
                  current.entries,
                  response.entries,
                ),
              },
        );
      }
    } catch (requestError: unknown) {
      if (requestVersion !== requestVersionRef.current) {
        return;
      }
      if (
        requestError instanceof ApiError &&
        requestError.status === 401
      ) {
        await invalidateSession(accessToken);
        return;
      }
      failedLoadMoreCursorRef.current = cursor;
      setLoadMoreError(
        requestError instanceof ApiError
          ? requestError.message
          : "다음 도감 목록을 불러오지 못했습니다.",
      );
    } finally {
      if (requestVersion === requestVersionRef.current) {
        loadingMoreRef.current = false;
        setIsLoadingMore(false);
      }
    }
  }, [accessToken, invalidateSession, nextCursor, user]);

  const loadChallenges = useCallback(async (): Promise<void> => {
    const requestVersion: number = ++challengeRequestVersionRef.current;
    if (!accessToken) {
      setChallengeProgress(null);
      return;
    }
    try {
      const response: ChallengeProgressResponse = await fetchChallenges(accessToken);
      if (requestVersion === challengeRequestVersionRef.current) {
        setChallengeProgress(response);
      }
    } catch {
      if (requestVersion === challengeRequestVersionRef.current) {
        setChallengeProgress(null);
      }
    }
  }, [accessToken]);

  useFocusEffect(
    useCallback((): (() => void) => {
      void loadCollection();
      void loadChallenges();
      return (): void => {
        requestVersionRef.current += 1;
        challengeRequestVersionRef.current += 1;
      };
    }, [loadChallenges, loadCollection]),
  );

  if (isAuthLoading) {
    return (
      <View style={styles.centeredState}>
        <ActivityIndicator color="#287A3F" size="large" />
      </View>
    );
  }

  if (!isAuthenticated || !user) {
    return <AuthenticationGuard returnTo="collection" />;
  }

  if (isLoading && collection === null) {
    return (
      <View style={styles.centeredState}>
        <ActivityIndicator color="#287A3F" size="large" />
        <Text style={styles.stateDescription}>나의 발견 기록을 모으고 있어요.</Text>
      </View>
    );
  }

  if (error && collection === null) {
    return (
      <View style={styles.centeredState}>
        <Text style={styles.stateTitle}>도감을 불러오지 못했어요</Text>
        <Text style={styles.stateDescription}>{error}</Text>
        <Pressable onPress={() => void loadCollection()} style={styles.retryButton}>
          <Text style={styles.retryButtonText}>다시 시도</Text>
        </Pressable>
      </View>
    );
  }

  const entries = collection?.entries ?? [];

  return (
    <FlatList
      contentContainerStyle={[
        styles.listContent,
        entries.length === 0 ? styles.emptyListContent : null,
      ]}
      data={entries}
      keyExtractor={(entry: ObservationCollectionEntryResponse): string =>
        entry.scientificName
      }
      ListEmptyComponent={
        <View style={styles.emptyState}>
          <Text style={styles.emptyIcon}>🌱</Text>
          <Text style={styles.stateTitle}>아직 발견한 식물이 없어요</Text>
          <Text style={styles.stateDescription}>
            밖으로 나가 첫 식물을 촬영하면 이곳에 도감이 만들어져요.
          </Text>
        </View>
      }
      ListHeaderComponent={
        <View style={styles.header}>
          <View style={styles.titleRow}>
            <View style={styles.titleGroup}>
              <Text style={styles.eyebrow}>나의 발견 기록</Text>
              <Text style={styles.title}>식물 도감</Text>
            </View>
            <Pressable
              accessibilityLabel="내가 남긴 커뮤니티 의견 보기"
              accessibilityRole="button"
              onPress={() => router.push("/identification-opinions")}
              style={({ pressed }) => [
                styles.myOpinionsButton,
                pressed ? styles.cardPressed : null,
              ]}
            >
              <Text style={styles.myOpinionsButtonText}>내 의견</Text>
              <Text style={styles.myOpinionsButtonArrow}>›</Text>
            </Pressable>
          </View>
          <View style={styles.summaryCard}>
            <View style={styles.summaryItem}>
              <Text style={styles.summaryValue}>{collection?.speciesCount ?? 0}</Text>
              <Text style={styles.summaryLabel}>발견한 식물 종류</Text>
            </View>
            <View style={styles.summaryDivider} />
            <View style={styles.summaryItem}>
              <Text style={styles.summaryValue}>
                {collection?.observationCount ?? 0}
              </Text>
              <Text style={styles.summaryLabel}>전체 관찰</Text>
            </View>
          </View>
          <Pressable
            accessibilityLabel="도전과제 보기"
            accessibilityRole="button"
            onPress={() => router.push("/challenges")}
            style={({ pressed }) => [
              styles.challengeButton,
              pressed ? styles.cardPressed : null,
            ]}
          >
            <View>
              <Text style={styles.challengeButtonEyebrow}>탐험 배지</Text>
              <Text style={styles.challengeButtonTitle}>도전과제</Text>
            </View>
            <View style={styles.challengeButtonProgress}>
              <Text style={styles.challengeButtonProgressText}>
                {challengeProgress?.completedCount ?? 0}/
                {challengeProgress?.totalCount ?? 9}
              </Text>
              <Text style={styles.challengeButtonArrow}>›</Text>
            </View>
          </Pressable>
          {error ? <Text style={styles.refreshError}>{error}</Text> : null}
        </View>
      }
      ListFooterComponent={
        isLoadingMore ? (
          <ActivityIndicator color="#287A3F" style={styles.loadMoreIndicator} />
        ) : loadMoreError ? (
          <View style={styles.loadMoreErrorContainer}>
            <Text style={styles.loadMoreError}>{loadMoreError}</Text>
            <Pressable
              accessibilityLabel="다음 도감 목록 다시 불러오기"
              accessibilityRole="button"
              onPress={() => void loadNextPage(true)}
              style={styles.loadMoreButton}
            >
              <Text style={styles.loadMoreButtonText}>다시 불러오기</Text>
            </Pressable>
          </View>
        ) : null
      }
      onEndReached={() => void loadNextPage()}
      onEndReachedThreshold={0.35}
      onRefresh={() => {
        void loadCollection();
        void loadChallenges();
      }}
      refreshing={isLoading}
      renderItem={({ item }: { item: ObservationCollectionEntryResponse }) => (
        <CollectionCard
          entry={item}
          onPress={() => {
            router.push({
              pathname: "/species/[scientificName]",
              params: {
                scientificName: item.scientificName,
                userId: String(user.id),
              },
            });
          }}
        />
      )}
    />
  );
}

const styles = StyleSheet.create({
  centeredState: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: 12,
    paddingHorizontal: 28,
    backgroundColor: "#F3F6F3",
  },
  listContent: {
    paddingHorizontal: 20,
    paddingTop: 20,
    paddingBottom: 32,
    gap: 12,
    backgroundColor: "#F3F6F3",
  },
  emptyListContent: { flexGrow: 1 },
  header: { gap: 4, marginBottom: 12 },
  titleRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: 12,
  },
  titleGroup: { flex: 1, gap: 4 },
  eyebrow: {
    color: "#4F7158",
    fontSize: 13,
    fontWeight: "700",
    letterSpacing: 0.5,
  },
  title: { color: "#18351F", fontSize: 30, fontWeight: "800" },
  myOpinionsButton: {
    flexDirection: "row",
    alignItems: "center",
    gap: 4,
    borderWidth: 1,
    borderColor: "#BFD2C3",
    borderRadius: 16,
    paddingHorizontal: 12,
    paddingVertical: 8,
    backgroundColor: "#FFFFFF",
  },
  myOpinionsButtonText: {
    color: "#287A3F",
    fontSize: 13,
    fontWeight: "800",
  },
  myOpinionsButtonArrow: {
    color: "#287A3F",
    fontSize: 20,
    lineHeight: 20,
  },
  summaryCard: {
    minHeight: 94,
    marginTop: 14,
    flexDirection: "row",
    alignItems: "center",
    borderRadius: 18,
    backgroundColor: "#287A3F",
  },
  summaryItem: { flex: 1, alignItems: "center", gap: 3 },
  summaryValue: { color: "#FFFFFF", fontSize: 27, fontWeight: "800" },
  summaryLabel: { color: "#DDEEE1", fontSize: 13, fontWeight: "600" },
  summaryDivider: { width: 1, height: 44, backgroundColor: "#65A476" },
  challengeButton: {
    minHeight: 76,
    marginTop: 10,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    paddingHorizontal: 18,
    borderWidth: 1,
    borderColor: "#CFE0D2",
    borderRadius: 17,
    backgroundColor: "#FFFFFF",
  },
  challengeButtonEyebrow: {
    color: "#4F7158",
    fontSize: 11,
    fontWeight: "700",
  },
  challengeButtonTitle: {
    marginTop: 3,
    color: "#18351F",
    fontSize: 17,
    fontWeight: "800",
  },
  challengeButtonProgress: {
    flexDirection: "row",
    alignItems: "center",
    gap: 8,
  },
  challengeButtonProgressText: {
    color: "#287A3F",
    fontSize: 15,
    fontWeight: "800",
  },
  challengeButtonArrow: {
    color: "#287A3F",
    fontSize: 25,
    lineHeight: 27,
  },
  refreshError: {
    marginTop: 8,
    color: "#A53A32",
    fontSize: 13,
    textAlign: "center",
  },
  loadMoreIndicator: { marginVertical: 16 },
  loadMoreErrorContainer: { alignItems: "center", gap: 8, paddingVertical: 16 },
  loadMoreError: { color: "#A53A32", fontSize: 13, textAlign: "center" },
  loadMoreButton: {
    borderWidth: 1,
    borderColor: "#BFD2C3",
    borderRadius: 14,
    paddingHorizontal: 14,
    paddingVertical: 8,
    backgroundColor: "#FFFFFF",
  },
  loadMoreButtonText: { color: "#287A3F", fontSize: 13, fontWeight: "800" },
  card: {
    minHeight: 112,
    flexDirection: "row",
    overflow: "hidden",
    borderWidth: 1,
    borderColor: "#DEE7DF",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
  },
  cardPressed: { opacity: 0.72 },
  cardImage: { width: 112, minHeight: 112, backgroundColor: "#E8EFE9" },
  imagePlaceholder: { alignItems: "center", justifyContent: "center" },
  imagePlaceholderIcon: { fontSize: 34 },
  cardContent: { flex: 1, justifyContent: "center", gap: 5, padding: 14 },
  cardTitleRow: { flexDirection: "row", alignItems: "center", gap: 8 },
  speciesName: { flex: 1, color: "#18351F", fontSize: 18, fontWeight: "800" },
  scientificName: { color: "#68746B", fontSize: 12, fontStyle: "italic" },
  discoveryDate: { color: "#4F7158", fontSize: 12, fontWeight: "600" },
  invisibleBadge: {
    alignSelf: "flex-start",
    borderRadius: 10,
    paddingHorizontal: 8,
    paddingVertical: 4,
    backgroundColor: "#C9CECA",
  },
  invisibleBadgeText: { color: "#505852", fontSize: 10, fontWeight: "800" },
  countBadge: {
    borderRadius: 12,
    paddingHorizontal: 9,
    paddingVertical: 4,
    backgroundColor: "#E4F2E7",
  },
  countBadgeText: { color: "#287A3F", fontSize: 11, fontWeight: "800" },
  emptyState: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: 10,
    paddingHorizontal: 24,
    paddingBottom: 80,
  },
  emptyIcon: { fontSize: 50 },
  stateTitle: { color: "#18351F", fontSize: 19, fontWeight: "800" },
  stateDescription: {
    color: "#66736A",
    fontSize: 14,
    lineHeight: 21,
    textAlign: "center",
  },
  retryButton: {
    marginTop: 6,
    borderRadius: 12,
    paddingHorizontal: 20,
    paddingVertical: 12,
    backgroundColor: "#287A3F",
  },
  retryButtonText: { color: "#FFFFFF", fontWeight: "700" },
});
