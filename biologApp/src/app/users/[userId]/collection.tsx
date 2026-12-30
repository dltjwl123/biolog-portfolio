import { ApiError } from "@/api/client";
import { Redirect, router, useFocusEffect, useLocalSearchParams } from "expo-router";
import { useCallback, useRef, useState } from "react";
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";

import {
  fetchObservationCollection,
  type ObservationCollectionEntryResponse,
  type ObservationCollectionResponse,
} from "@/api/observations";
import {
  OPTIONAL_AUTHENTICATION_APIS,
  useApiClient,
} from "@/api/useApiClient";
import { CollectionActivityItem } from "@/features/profile/components/ProfileActivityItems";
import { firstRouteParameter } from "@/utils/routeParams";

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

export default function UserCollectionRoute(): React.JSX.Element {
  const parameters = useLocalSearchParams<{ userId?: string | string[] }>();
  const userIdParameter: string | null = firstRouteParameter(parameters.userId);
  const userId: number = Number(userIdParameter);
  const { requestOptionalAuth } = useApiClient();
  const requestVersionRef = useRef<number>(0);
  const loadingMoreRef = useRef<boolean>(false);
  const failedLoadMoreCursorRef = useRef<string | null>(null);
  const [collection, setCollection] =
    useState<ObservationCollectionResponse | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isLoadingMore, setIsLoadingMore] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const nextCursor: string | null = collection?.nextCursor ?? null;

  const load = useCallback(async (): Promise<void> => {
    if (!Number.isInteger(userId) || userId <= 0) {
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
      const response = await requestOptionalAuth(
        OPTIONAL_AUTHENTICATION_APIS.userActivityCollection,
        (accessToken) => fetchObservationCollection(accessToken, userId),
      );
      if (requestVersion === requestVersionRef.current) {
        setCollection(response);
      }
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : "도감을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsLoading(false);
      }
    }
  }, [requestOptionalAuth, userId]);

  const loadNextPage = useCallback(async (
    manualRetry: boolean = false,
  ): Promise<void> => {
    if (
      !Number.isInteger(userId) ||
      userId <= 0 ||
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
      const response: ObservationCollectionResponse = await requestOptionalAuth(
        OPTIONAL_AUTHENTICATION_APIS.userActivityCollection,
        (accessToken: string | undefined) =>
          fetchObservationCollection(accessToken, userId, cursor),
      );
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
      if (requestVersion === requestVersionRef.current) {
        failedLoadMoreCursorRef.current = cursor;
        setLoadMoreError(
          requestError instanceof ApiError
            ? requestError.message
            : "다음 도감 목록을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        loadingMoreRef.current = false;
        setIsLoadingMore(false);
      }
    }
  }, [nextCursor, requestOptionalAuth, userId]);

  useFocusEffect(
    useCallback((): (() => void) => {
      void load();
      return (): void => {
        requestVersionRef.current += 1;
      };
    }, [load]),
  );

  if (!Number.isInteger(userId) || userId <= 0) {
    return <Redirect href="/" />;
  }

  const entries: ObservationCollectionEntryResponse[] = collection?.entries ?? [];

  return (
    <SafeAreaView style={styles.safeArea}>
      <View style={styles.topBar}>
        <Pressable
          accessibilityLabel="이전 화면으로 돌아가기"
          accessibilityRole="button"
          onPress={() => router.back()}
          style={styles.backButton}
        >
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text style={styles.topBarTitle}>도감</Text>
        <View style={styles.topBarSpacer} />
      </View>
      {isLoading && collection === null ? (
        <View style={styles.centeredState}>
          <ActivityIndicator color="#287A3F" size="large" />
        </View>
      ) : error && collection === null ? (
        <View style={styles.centeredState}>
          <Text style={styles.stateTitle}>도감을 불러오지 못했어요</Text>
          <Text style={styles.stateDescription}>{error}</Text>
          <Pressable onPress={() => void load()} style={styles.retryButton}>
            <Text style={styles.retryText}>다시 시도</Text>
          </Pressable>
        </View>
      ) : (
        <FlatList
          contentContainerStyle={[
            styles.listContent,
            entries.length === 0 ? styles.emptyList : null,
          ]}
          data={entries}
          keyExtractor={(entry: ObservationCollectionEntryResponse): string =>
            entry.scientificName
          }
          ListEmptyComponent={
            <View style={styles.centeredState}>
              <Text style={styles.stateTitle}>아직 등록된 관찰 기록이 없어요</Text>
            </View>
          }
          ListHeaderComponent={
            <View style={styles.summaryCard}>
              <Text style={styles.summaryValue}>{collection?.speciesCount ?? 0}종</Text>
              <Text style={styles.summaryText}>
                전체 {collection?.observationCount ?? 0}회 관찰
              </Text>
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
          onRefresh={() => void load()}
          refreshing={isLoading}
          renderItem={({ item }: { item: ObservationCollectionEntryResponse }) => (
            <View style={styles.itemCard}>
              <CollectionActivityItem
                entry={item}
                onPress={() =>
                  router.push({
                    pathname: "/species/[scientificName]",
                    params: {
                      scientificName: item.scientificName,
                      userId: String(userId),
                    },
                  })
                }
              />
            </View>
          )}
        />
      )}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: "#F3F6F3" },
  topBar: {
    minHeight: 56,
    flexDirection: "row",
    alignItems: "center",
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: "#DCE5DD",
    backgroundColor: "#FFFFFF",
  },
  backButton: { width: 56, height: 56, alignItems: "center", justifyContent: "center" },
  backButtonText: { color: "#18351F", fontSize: 38, lineHeight: 42 },
  topBarTitle: { flex: 1, color: "#18351F", fontSize: 17, fontWeight: "800", textAlign: "center" },
  topBarSpacer: { width: 56 },
  centeredState: { flex: 1, alignItems: "center", justifyContent: "center", gap: 12, padding: 24 },
  stateTitle: { color: "#18351F", fontSize: 17, fontWeight: "800", textAlign: "center" },
  stateDescription: { color: "#718077", fontSize: 13, textAlign: "center" },
  retryButton: { paddingHorizontal: 16, paddingVertical: 10 },
  retryText: { color: "#287A3F", fontSize: 13, fontWeight: "800" },
  listContent: { gap: 10, padding: 20 },
  emptyList: { flexGrow: 1 },
  summaryCard: { marginBottom: 6, padding: 16, borderRadius: 16, backgroundColor: "#FFFFFF" },
  summaryValue: { color: "#23442B", fontSize: 22, fontWeight: "800" },
  summaryText: { marginTop: 4, color: "#718077", fontSize: 12 },
  refreshError: { marginTop: 8, color: "#A53A32", fontSize: 11 },
  loadMoreIndicator: { marginVertical: 16 },
  loadMoreErrorContainer: { alignItems: "center", gap: 8, paddingVertical: 16 },
  loadMoreError: { color: "#A53A32", fontSize: 12, textAlign: "center" },
  loadMoreButton: {
    borderWidth: 1,
    borderColor: "#BFD2C3",
    borderRadius: 14,
    paddingHorizontal: 14,
    paddingVertical: 8,
    backgroundColor: "#FFFFFF",
  },
  loadMoreButtonText: { color: "#287A3F", fontSize: 13, fontWeight: "800" },
  itemCard: { paddingHorizontal: 14, borderRadius: 14, backgroundColor: "#FFFFFF" },
});
