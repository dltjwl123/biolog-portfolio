import {
  router,
  useFocusEffect,
  useLocalSearchParams,
} from "expo-router";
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
import { useSafeAreaInsets } from "react-native-safe-area-context";

import { ApiError } from "@/api/client";
import {
  fetchObservationCollectionSpecies,
  fetchPublicCatalogSpecies,
  type ObservationCollectionSpeciesObservationResponse,
  type ObservationCollectionSpeciesResponse,
  type PublicCatalogSpeciesResponse,
} from "@/api/observations";
import {
  OPTIONAL_AUTHENTICATION_APIS,
  useApiClient,
} from "@/api/useApiClient";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { shouldShowScientificName } from "@/domain/speciesName";
import { formatLocalDate, formatLocalDateTime } from "@/utils/dateTime";
import { firstRouteParameter } from "@/utils/routeParams";

interface SpeciesDetails {
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  scientificName: string;
  observationCount: number;
  firstObservedAt: string;
  lastObservedAt: string;
  representativeImageUrl: string | null;
  representativeObservationId?: string;
  observations: ObservationCollectionSpeciesObservationResponse[];
  nextCursor: string | null;
}

function toPublicSpeciesDetails(
  response: PublicCatalogSpeciesResponse,
): SpeciesDetails {
  return {
    ...response,
    observations: response.observations.map(
      (observation): ObservationCollectionSpeciesObservationResponse => ({
        ...observation,
        isInvisible: false,
      }),
    ),
  };
}

function mergeObservations(
  current: ObservationCollectionSpeciesObservationResponse[],
  incoming: ObservationCollectionSpeciesObservationResponse[],
): ObservationCollectionSpeciesObservationResponse[] {
  const seen = new Set<string>();
  return [...current, ...incoming].filter(
    (observation: ObservationCollectionSpeciesObservationResponse): boolean => {
      if (seen.has(observation.observationId)) {
        return false;
      }
      seen.add(observation.observationId);
      return true;
    },
  );
}

interface ObservationCardProps {
  observation: ObservationCollectionSpeciesObservationResponse;
  onPress: () => void;
}

function ObservationCard({
  observation,
  onPress,
}: ObservationCardProps): React.JSX.Element {
  return (
    <Pressable
      accessibilityLabel={`${formatLocalDateTime(observation.capturedAt)} 관찰 상세 보기${
        observation.isInvisible ? ", 비공개 관찰" : ""
      }`}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.observationCard,
        pressed ? styles.pressed : null,
      ]}
    >
      {observation.imageUrl ? (
        <Image
          accessibilityLabel="관찰 기록 사진"
          source={{ uri: observation.imageUrl }}
          style={styles.observationImage}
        />
      ) : (
        <View style={[styles.observationImage, styles.imagePlaceholder]}>
          <Text style={styles.observationPlaceholderIcon}>🌿</Text>
        </View>
      )}
      <View style={styles.observationContent}>
        <View style={styles.observationLabelRow}>
          <Text style={styles.observationLabel}>관찰 기록</Text>
          {observation.isInvisible ? (
            <View style={styles.invisibleBadge}>
              <Text style={styles.invisibleBadgeText}>비공개</Text>
            </View>
          ) : null}
        </View>
        <Text style={styles.observationDate}>
          {formatLocalDateTime(observation.capturedAt)}
        </Text>
      </View>
    </Pressable>
  );
}

export default function SpeciesDetailScreen(): React.JSX.Element {
  const parameters = useLocalSearchParams<{
    scientificName?: string | string[];
    userId?: string | string[];
  }>();
  const scientificName = firstRouteParameter(parameters.scientificName);
  const userIdParameter: string | null = firstRouteParameter(parameters.userId);
  const insets = useSafeAreaInsets();
  const { user } = useAuth();
  const { requestOptionalAuth } = useApiClient();
  const isPublicCatalog: boolean = userIdParameter === null;
  const collectionUserId: number = userIdParameter
    ? Number(userIdParameter)
    : Number.NaN;
  const hasValidCollectionUserId: boolean =
    Number.isInteger(collectionUserId) && collectionUserId > 0;
  const hasValidSpeciesContext: boolean =
    isPublicCatalog || hasValidCollectionUserId;
  const isOwnCollection: boolean = user?.id === collectionUserId;
  const requestVersionRef = useRef<number>(0);
  const loadingMoreRef = useRef<boolean>(false);
  const failedLoadMoreCursorRef = useRef<string | null>(null);
  const [species, setSpecies] = useState<SpeciesDetails | null>(null);
  const [isInitialLoading, setIsInitialLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [isLoadingMore, setIsLoadingMore] = useState<boolean>(false);
  const [initialError, setInitialError] = useState<string | null>(null);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const nextCursor: string | null = species?.nextCursor ?? null;

  const handleRequestError = useCallback(
    (requestError: unknown): string => {
      if (
        !isPublicCatalog &&
        requestError instanceof ApiError &&
        requestError.status === 403
      ) {
        return "비공개 활동 내역입니다.";
      }
      return requestError instanceof ApiError
        ? requestError.message
        : "식물 도감 상세 정보를 불러오지 못했습니다.";
    },
    [isPublicCatalog],
  );

  const fetchSpeciesPage = useCallback(
    async (cursor?: string): Promise<SpeciesDetails> => {
      if (!scientificName) {
        throw new ApiError("식물 정보를 찾을 수 없어요. 도감에서 다시 선택해주세요.");
      }
      if (isPublicCatalog) {
        const response: PublicCatalogSpeciesResponse =
          await fetchPublicCatalogSpecies(scientificName, cursor);
        return toPublicSpeciesDetails(response);
      }
      const response: ObservationCollectionSpeciesResponse =
        await requestOptionalAuth(
          OPTIONAL_AUTHENTICATION_APIS.userActivityCollection,
          (optionalAccessToken) =>
            fetchObservationCollectionSpecies(
              optionalAccessToken,
              collectionUserId,
              scientificName,
              cursor,
            ),
        );
      return response;
    },
    [collectionUserId, isPublicCatalog, requestOptionalAuth, scientificName],
  );

  const loadFirstPage = useCallback(
    async (refreshing: boolean): Promise<void> => {
      if (!hasValidSpeciesContext || !scientificName) {
        setIsInitialLoading(false);
        return;
      }

      const requestVersion: number = ++requestVersionRef.current;
      loadingMoreRef.current = false;
      failedLoadMoreCursorRef.current = null;
      setIsLoadingMore(false);
      setLoadMoreError(null);
      setInitialError(null);
      if (refreshing) {
        setIsRefreshing(true);
      } else {
        setIsInitialLoading(true);
      }
      try {
        const response: SpeciesDetails = await fetchSpeciesPage();
        if (requestVersion === requestVersionRef.current) {
          setSpecies(response);
        }
      } catch (requestError: unknown) {
        if (requestVersion !== requestVersionRef.current) {
          return;
        }
        const message: string = handleRequestError(requestError);
        if (requestVersion === requestVersionRef.current) {
          setInitialError(message);
        }
      } finally {
        if (requestVersion === requestVersionRef.current) {
          setIsInitialLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [
      fetchSpeciesPage,
      handleRequestError,
      hasValidSpeciesContext,
      scientificName,
    ],
  );

  const loadNextPage = useCallback(async (
    manualRetry: boolean = false,
  ): Promise<void> => {
    if (
      !hasValidSpeciesContext ||
      !scientificName ||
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
      const response: SpeciesDetails = await fetchSpeciesPage(cursor);
      if (requestVersion === requestVersionRef.current) {
        failedLoadMoreCursorRef.current = null;
        setSpecies((current: SpeciesDetails | null) =>
          current === null
            ? response
            : {
                ...response,
                observations: mergeObservations(
                  current.observations,
                  response.observations,
                ),
              },
        );
      }
    } catch (requestError: unknown) {
      if (requestVersion !== requestVersionRef.current) {
        return;
      }
      const message: string = handleRequestError(requestError);
      if (requestVersion === requestVersionRef.current) {
        failedLoadMoreCursorRef.current = cursor;
        setLoadMoreError(message);
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        loadingMoreRef.current = false;
        setIsLoadingMore(false);
      }
    }
  }, [
    fetchSpeciesPage,
    handleRequestError,
    hasValidSpeciesContext,
    nextCursor,
    scientificName,
  ]);

  useFocusEffect(
    useCallback((): (() => void) => {
      void loadFirstPage(false);
      return (): void => {
        requestVersionRef.current += 1;
        loadingMoreRef.current = false;
        failedLoadMoreCursorRef.current = null;
      };
    }, [loadFirstPage]),
  );

  const goBack = (): void => {
    if (router.canGoBack()) {
      router.back();
    } else if (isPublicCatalog) {
      router.replace("/catalog");
    } else if (isOwnCollection) {
      router.replace("/(tabs)/collection");
    } else if (hasValidCollectionUserId) {
      router.replace({
        pathname: "/users/[userId]/collection",
        params: { userId: String(collectionUserId) },
      });
    } else {
      router.replace("/");
    }
  };

  const screenInsets = {
    paddingTop: insets.top,
    paddingLeft: insets.left,
    paddingRight: insets.right,
  };

  if (!scientificName || !hasValidSpeciesContext) {
    return (
      <View style={[styles.centeredState, screenInsets]}>
        <Text style={styles.stateTitle}>식물 정보를 찾을 수 없어요</Text>
        <Text style={styles.stateDescription}>도감에서 식물을 다시 선택해 주세요.</Text>
        <Pressable onPress={goBack} style={styles.primaryButton}>
          <Text style={styles.primaryButtonText}>도감으로 돌아가기</Text>
        </Pressable>
      </View>
    );
  }

  if (isInitialLoading && species === null) {
    return (
      <View style={[styles.centeredState, screenInsets]}>
        <ActivityIndicator color="#287A3F" size="large" />
        <Text style={styles.stateDescription}>식물의 발견 기록을 모으고 있어요.</Text>
      </View>
    );
  }

  if (initialError && species === null) {
    return (
      <View style={[styles.centeredState, screenInsets]}>
        <Text style={styles.stateTitle}>상세 정보를 불러오지 못했어요</Text>
        <Text style={styles.stateDescription}>{initialError}</Text>
        <Pressable
          onPress={() => void loadFirstPage(false)}
          style={styles.primaryButton}
        >
          <Text style={styles.primaryButtonText}>다시 시도</Text>
        </Pressable>
        <Pressable onPress={goBack} style={styles.secondaryButton}>
          <Text style={styles.secondaryButtonText}>뒤로가기</Text>
        </Pressable>
      </View>
    );
  }

  const observations = species?.observations ?? [];

  return (
    <View style={[styles.container, screenInsets]}>
      <View style={styles.topBar}>
        <Pressable
          accessibilityLabel="도감으로 돌아가기"
          accessibilityRole="button"
          onPress={goBack}
          style={({ pressed }) => [
            styles.backButton,
            pressed ? styles.pressed : null,
          ]}
        >
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text numberOfLines={1} style={styles.topBarTitle}>식물 상세</Text>
        <View style={styles.topBarSpacer} />
      </View>
      <FlatList
        contentContainerStyle={styles.listContent}
        data={observations}
        keyExtractor={(
          observation: ObservationCollectionSpeciesObservationResponse,
        ): string => observation.observationId}
        ListEmptyComponent={
          <View style={styles.emptyRecords}>
            <Text style={styles.stateDescription}>표시할 관찰 기록이 없습니다.</Text>
          </View>
        }
        ListFooterComponent={
          <View style={styles.footer}>
            {isLoadingMore ? (
              <ActivityIndicator color="#287A3F" size="small" />
            ) : null}
            {loadMoreError ? (
              <>
                <Text style={styles.loadMoreError}>{loadMoreError}</Text>
                <Pressable
                  onPress={() => void loadNextPage(true)}
                  style={styles.loadMoreButton}
                >
                  <Text style={styles.loadMoreButtonText}>다시 불러오기</Text>
                </Pressable>
              </>
            ) : null}
            {!isLoadingMore && !loadMoreError && observations.length > 0 &&
            species?.nextCursor === null ? (
              <Text style={styles.endText}>모든 관찰 기록을 확인했어요.</Text>
            ) : null}
          </View>
        }
        ListHeaderComponent={
          species ? (
            <View style={styles.headerContent}>
              {species.representativeImageUrl ? (
                <View>
                  <Image
                    accessibilityLabel={`${species.speciesName} 대표 사진`}
                    source={{ uri: species.representativeImageUrl }}
                    style={styles.heroImage}
                  />
                  {isPublicCatalog && species.representativeObservationId ? (
                    <Pressable
                      accessibilityRole="button"
                      onPress={() => router.push({
                        pathname: "/observations/[observationId]",
                        params: { observationId: species.representativeObservationId! },
                      })}
                      style={styles.heroSourceButton}
                    >
                      <Text style={styles.heroSourceText}>대표 사진의 관찰 기록 보기</Text>
                    </Pressable>
                  ) : null}
                </View>
              ) : (
                <View style={[styles.heroImage, styles.imagePlaceholder]}>
                  <Text style={styles.heroPlaceholderIcon}>🌿</Text>
                </View>
              )}
              <View style={styles.speciesInfo}>
                <Text style={styles.speciesName}>{species.speciesName}</Text>
                {shouldShowScientificName(species) ? (
                  <Text style={styles.scientificName}>{species.scientificName}</Text>
                ) : null}
                <View style={styles.summaryRow}>
                  <View style={styles.summaryItem}>
                    <Text style={styles.summaryLabel}>최초 발견</Text>
                    <Text style={styles.summaryValue}>
                      {formatLocalDate(species.firstObservedAt, "long")}
                    </Text>
                  </View>
                  <View style={styles.summaryDivider} />
                  <View style={styles.summaryItem}>
                    <Text style={styles.summaryLabel}>최근 발견</Text>
                    <Text style={styles.summaryValue}>
                      {formatLocalDate(species.lastObservedAt, "long")}
                    </Text>
                  </View>
                </View>
                <View style={styles.recordHeadingRow}>
                  <Text style={styles.recordHeading}>
                    {isPublicCatalog ? "모두의 관찰 기록" : "관찰 기록"}
                  </Text>
                  <Text style={styles.recordCount}>{species.observationCount}회</Text>
                </View>
                {initialError ? (
                  <Text style={styles.refreshError}>{initialError}</Text>
                ) : null}
              </View>
            </View>
          ) : null
        }
        onEndReached={() => void loadNextPage()}
        onEndReachedThreshold={0.35}
        onRefresh={() => void loadFirstPage(true)}
        refreshing={isRefreshing}
        renderItem={({
          item,
        }: {
          item: ObservationCollectionSpeciesObservationResponse;
        }) => (
          <ObservationCard
            observation={item}
            onPress={() => {
              router.push({
                pathname: "/observations/[observationId]",
                params: { observationId: item.observationId },
              });
            }}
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
    paddingHorizontal: 28,
    backgroundColor: "#F3F6F3",
  },
  topBar: {
    minHeight: 56,
    flexDirection: "row",
    alignItems: "center",
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: "#DCE5DD",
    backgroundColor: "#FFFFFF",
  },
  backButton: {
    width: 56,
    height: 56,
    alignItems: "center",
    justifyContent: "center",
  },
  backButtonText: { color: "#18351F", fontSize: 38, lineHeight: 42 },
  topBarTitle: {
    flex: 1,
    color: "#18351F",
    fontSize: 17,
    fontWeight: "800",
    textAlign: "center",
  },
  topBarSpacer: { width: 56 },
  pressed: { opacity: 0.55 },
  listContent: { paddingBottom: 32, gap: 12 },
  headerContent: { gap: 0, marginBottom: 4 },
  heroImage: { width: "100%", height: 280, backgroundColor: "#E2EAE3" },
  heroSourceButton: { position: "absolute", right: 12, bottom: 12, borderRadius: 14, paddingHorizontal: 12, paddingVertical: 8, backgroundColor: "rgba(24, 53, 31, 0.82)" },
  heroSourceText: { color: "#FFFFFF", fontSize: 11, fontWeight: "800" },
  imagePlaceholder: { alignItems: "center", justifyContent: "center" },
  heroPlaceholderIcon: { fontSize: 64 },
  speciesInfo: { gap: 7, paddingHorizontal: 20, paddingTop: 20 },
  speciesName: { color: "#18351F", fontSize: 30, fontWeight: "800" },
  scientificName: {
    color: "#66736A",
    fontSize: 15,
    fontStyle: "italic",
  },
  summaryRow: {
    minHeight: 84,
    marginTop: 12,
    flexDirection: "row",
    alignItems: "center",
    borderWidth: 1,
    borderColor: "#DCE7DE",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
  },
  summaryItem: { flex: 1, alignItems: "center", gap: 5, paddingHorizontal: 8 },
  summaryLabel: { color: "#718077", fontSize: 12, fontWeight: "600" },
  summaryValue: { color: "#23442B", fontSize: 13, fontWeight: "800" },
  summaryDivider: { width: 1, height: 42, backgroundColor: "#DCE7DE" },
  recordHeadingRow: {
    marginTop: 18,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  recordHeading: { color: "#18351F", fontSize: 20, fontWeight: "800" },
  recordCount: { color: "#287A3F", fontSize: 14, fontWeight: "800" },
  refreshError: { color: "#A53A32", fontSize: 13, textAlign: "center" },
  observationCard: {
    minHeight: 92,
    marginHorizontal: 20,
    flexDirection: "row",
    overflow: "hidden",
    borderWidth: 1,
    borderColor: "#DEE7DF",
    borderRadius: 14,
    backgroundColor: "#FFFFFF",
  },
  observationImage: { width: 92, minHeight: 92, backgroundColor: "#E8EFE9" },
  observationPlaceholderIcon: { fontSize: 30 },
  observationContent: { flex: 1, justifyContent: "center", gap: 5, padding: 14 },
  observationLabelRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: 8,
  },
  observationLabel: { color: "#4F7158", fontSize: 12, fontWeight: "700" },
  invisibleBadge: {
    borderRadius: 10,
    paddingHorizontal: 8,
    paddingVertical: 4,
    backgroundColor: "#C9CECA",
  },
  invisibleBadgeText: { color: "#505852", fontSize: 10, fontWeight: "800" },
  observationDate: { color: "#18351F", fontSize: 15, fontWeight: "800" },
  emptyRecords: { alignItems: "center", paddingHorizontal: 20, paddingVertical: 36 },
  footer: { minHeight: 52, alignItems: "center", justifyContent: "center", gap: 8 },
  loadMoreError: { color: "#A53A32", fontSize: 12, textAlign: "center" },
  loadMoreButton: {
    borderRadius: 10,
    paddingHorizontal: 14,
    paddingVertical: 8,
    backgroundColor: "#E3F1E6",
  },
  loadMoreButtonText: { color: "#287A3F", fontSize: 12, fontWeight: "800" },
  endText: { color: "#7A877D", fontSize: 12 },
  stateTitle: { color: "#18351F", fontSize: 20, fontWeight: "800" },
  stateDescription: {
    color: "#66736A",
    fontSize: 14,
    lineHeight: 21,
    textAlign: "center",
  },
  primaryButton: {
    marginTop: 4,
    borderRadius: 12,
    paddingHorizontal: 20,
    paddingVertical: 12,
    backgroundColor: "#287A3F",
  },
  primaryButtonText: { color: "#FFFFFF", fontWeight: "800" },
  secondaryButton: { paddingHorizontal: 20, paddingVertical: 10 },
  secondaryButtonText: { color: "#4F7158", fontWeight: "700" },
});
