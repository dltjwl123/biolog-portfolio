import { ApiError } from "@/api/client";
import { router, useFocusEffect } from "expo-router";
import { useCallback, useRef, useState } from "react";
import {
  ActivityIndicator,
  FlatList,
  Image,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import {
  fetchPublicCatalog,
  type PublicCatalogEntry,
  type PublicCatalogResponse,
} from "@/api/observations";
import { shouldShowScientificName } from "@/domain/speciesName";

const CATALOG_PAGE_SIZE = 20;
const SEARCH_DEBOUNCE_MS = 250;

function mergeEntries(
  current: PublicCatalogEntry[],
  incoming: PublicCatalogEntry[],
): PublicCatalogEntry[] {
  const seen = new Set<string>();
  return [...current, ...incoming].filter((entry: PublicCatalogEntry): boolean => {
    const key: string = entry.scientificName.trim().toLowerCase();
    if (seen.has(key)) {
      return false;
    }
    seen.add(key);
    return true;
  });
}

interface CatalogCardProps {
  entry: PublicCatalogEntry;
  onPress: () => void;
}

function CatalogCard({ entry, onPress }: CatalogCardProps): React.JSX.Element {
  return (
    <Pressable
      accessibilityLabel={`${entry.speciesName}, 공개된 관찰 기록 ${entry.observationCount}회, 상세 보기`}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed ? styles.pressed : null]}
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
        <Text style={styles.cardDescription}>모두가 공개한 관찰 기록</Text>
      </View>
    </Pressable>
  );
}

export default function PublicCatalogScreen(): React.JSX.Element {
  const insets = useSafeAreaInsets();
  const requestVersionRef = useRef<number>(0);
  const loadingMoreRef = useRef<boolean>(false);
  const failedLoadMoreCursorRef = useRef<string | null>(null);
  const searchNameRef = useRef<string>("");
  const searchDebounceTimerRef = useRef<ReturnType<typeof setTimeout> | null>(
    null,
  );
  const [catalog, setCatalog] = useState<PublicCatalogResponse | null>(null);
  const [searchName, setSearchName] = useState<string>("");
  const [isInitialLoading, setIsInitialLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [isLoadingMore, setIsLoadingMore] = useState<boolean>(false);
  const [initialError, setInitialError] = useState<string | null>(null);
  const [loadMoreError, setLoadMoreError] = useState<string | null>(null);
  const nextCursor: string | null = catalog?.nextCursor ?? null;

  const loadFirstPage = useCallback(
    async (refreshing: boolean, requestedSearchName: string): Promise<void> => {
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
        const response: PublicCatalogResponse = await fetchPublicCatalog(
          CATALOG_PAGE_SIZE,
          undefined,
          requestedSearchName,
        );
        if (requestVersion === requestVersionRef.current) {
          setCatalog(response);
        }
      } catch (requestError: unknown) {
        if (requestVersion === requestVersionRef.current) {
          setInitialError(
            requestError instanceof ApiError
              ? requestError.message
              : "모두의 도감을 불러오지 못했습니다.",
          );
        }
      } finally {
        if (requestVersion === requestVersionRef.current) {
          setIsInitialLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [],
  );

  const loadNextPage = useCallback(async (
    manualRetry: boolean = false,
  ): Promise<void> => {
    if (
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
      const response: PublicCatalogResponse = await fetchPublicCatalog(
        CATALOG_PAGE_SIZE,
        cursor,
        searchNameRef.current,
      );
      if (requestVersion === requestVersionRef.current) {
        failedLoadMoreCursorRef.current = null;
        setCatalog((current: PublicCatalogResponse | null) =>
          current === null
            ? response
            : {
                entries: mergeEntries(current.entries, response.entries),
                nextCursor: response.nextCursor,
              },
        );
      }
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        failedLoadMoreCursorRef.current = cursor;
        setLoadMoreError(
          requestError instanceof ApiError
            ? requestError.message
            : "다음 식물 목록을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        loadingMoreRef.current = false;
        setIsLoadingMore(false);
      }
    }
  }, [nextCursor]);

  const handleSearchNameChange = useCallback(
    (nextSearchName: string): void => {
      setSearchName(nextSearchName);
      searchNameRef.current = nextSearchName;
      requestVersionRef.current += 1;
      loadingMoreRef.current = false;
      failedLoadMoreCursorRef.current = null;
      setIsLoadingMore(false);
      setLoadMoreError(null);
      setInitialError(null);
      setIsInitialLoading(true);
      setCatalog((current: PublicCatalogResponse | null) =>
        current === null ? null : { entries: [], nextCursor: null },
      );

      if (searchDebounceTimerRef.current !== null) {
        clearTimeout(searchDebounceTimerRef.current);
      }
      searchDebounceTimerRef.current = setTimeout((): void => {
        searchDebounceTimerRef.current = null;
        void loadFirstPage(false, nextSearchName);
      }, SEARCH_DEBOUNCE_MS);
    },
    [loadFirstPage],
  );

  useFocusEffect(
    useCallback((): (() => void) => {
      void loadFirstPage(false, searchNameRef.current);
      return (): void => {
        if (searchDebounceTimerRef.current !== null) {
          clearTimeout(searchDebounceTimerRef.current);
          searchDebounceTimerRef.current = null;
        }
        requestVersionRef.current += 1;
        loadingMoreRef.current = false;
        failedLoadMoreCursorRef.current = null;
      };
    }, [loadFirstPage]),
  );

  const goBack = (): void => {
    if (router.canGoBack()) {
      router.back();
    } else {
      router.replace("/(tabs)/home");
    }
  };

  const screenInsets = {
    paddingTop: insets.top,
    paddingLeft: insets.left,
    paddingRight: insets.right,
  };

  if (isInitialLoading && catalog === null) {
    return (
      <View style={[styles.centeredState, screenInsets]}>
        <ActivityIndicator color="#287A3F" size="large" />
        <Text style={styles.stateDescription}>함께 발견한 식물을 모으고 있어요.</Text>
      </View>
    );
  }

  if (initialError && catalog === null) {
    return (
      <View style={[styles.centeredState, screenInsets]}>
        <Text style={styles.stateTitle}>모두의 도감을 불러오지 못했어요</Text>
        <Text style={styles.stateDescription}>{initialError}</Text>
        <Pressable
          onPress={() => void loadFirstPage(false, searchNameRef.current)}
          style={styles.primaryButton}
        >
          <Text style={styles.primaryButtonText}>다시 시도</Text>
        </Pressable>
        <Pressable onPress={goBack} style={styles.secondaryButton}>
          <Text style={styles.secondaryButtonText}>홈으로 돌아가기</Text>
        </Pressable>
      </View>
    );
  }

  const entries: PublicCatalogEntry[] = catalog?.entries ?? [];

  return (
    <View style={[styles.container, screenInsets]}>
      <View style={styles.topBar}>
        <Pressable
          accessibilityLabel="홈으로 돌아가기"
          accessibilityRole="button"
          onPress={goBack}
          style={({ pressed }) => [
            styles.backButton,
            pressed ? styles.pressed : null,
          ]}
        >
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text style={styles.topBarTitle}>모두의 도감</Text>
        <View style={styles.topBarSpacer} />
      </View>
      <FlatList
        contentContainerStyle={[
          styles.listContent,
          entries.length === 0 ? styles.emptyListContent : null,
        ]}
        data={entries}
        keyExtractor={(entry: PublicCatalogEntry): string =>
          entry.scientificName.trim().toLowerCase()
        }
        ListEmptyComponent={
          isInitialLoading ? (
            <View style={styles.emptyState}>
              <ActivityIndicator color="#287A3F" size="small" />
              <Text style={styles.stateDescription}>검색하고 있어요.</Text>
            </View>
          ) : initialError ? null : (
            <View style={styles.emptyState}>
              <Text style={styles.emptyIcon}>🌱</Text>
              <Text style={styles.stateTitle}>
                {searchName.trim()
                  ? "검색 결과가 없어요"
                  : "아직 공개된 식물이 없어요"}
              </Text>
              <Text style={styles.stateDescription}>
                {searchName.trim()
                  ? "다른 식물 이름이나 학명으로 검색해 보세요."
                  : "첫 번째 공개된 관찰 기록이 등록되면 이곳에 모두의 도감이 만들어져요."}
              </Text>
            </View>
          )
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
            {!isLoadingMore && !loadMoreError && entries.length > 0 &&
            catalog?.nextCursor === null ? (
              <Text style={styles.endText}>모든 식물을 확인했어요.</Text>
            ) : null}
          </View>
        }
        ListHeaderComponent={
          <View style={styles.header}>
            <Text style={styles.eyebrow}>함께 만든 발견 기록</Text>
            <Text style={styles.title}>모두의 도감</Text>
            <Text style={styles.headerDescription}>
              탐험가들이 공개한 식물을 가나다순으로 모았어요.
            </Text>
            <View style={styles.searchContainer}>
              <Text style={styles.searchIcon}>⌕</Text>
              <TextInput
                accessibilityLabel="모두의 도감 검색"
                autoCapitalize="none"
                autoCorrect={false}
                onChangeText={handleSearchNameChange}
                placeholder="식물 이름이나 학명을 검색해 보세요"
                placeholderTextColor="#89938B"
                returnKeyType="search"
                style={styles.searchInput}
                value={searchName}
              />
              {isInitialLoading && catalog !== null ? (
                <ActivityIndicator color="#287A3F" size="small" />
              ) : searchName.length > 0 ? (
                <Pressable
                  accessibilityLabel="검색어 지우기"
                  accessibilityRole="button"
                  hitSlop={8}
                  onPress={() => handleSearchNameChange("")}
                  style={({ pressed }) =>
                    pressed ? styles.clearButtonPressed : null
                  }
                >
                  <Text style={styles.clearButtonText}>×</Text>
                </Pressable>
              ) : null}
            </View>
            {initialError ? (
              <Text style={styles.refreshError}>{initialError}</Text>
            ) : null}
          </View>
        }
        onEndReached={() => void loadNextPage()}
        onEndReachedThreshold={0.35}
        onRefresh={() => void loadFirstPage(true, searchNameRef.current)}
        keyboardShouldPersistTaps="handled"
        refreshing={isRefreshing}
        renderItem={({ item }: { item: PublicCatalogEntry }) => (
          <CatalogCard
            entry={item}
            onPress={() => {
              router.push({
                pathname: "/species/[scientificName]",
                params: { scientificName: item.scientificName },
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
  pressed: { opacity: 0.6 },
  listContent: {
    paddingHorizontal: 20,
    paddingTop: 20,
    paddingBottom: 32,
    gap: 12,
  },
  emptyListContent: { flexGrow: 1 },
  header: { gap: 5, marginBottom: 14 },
  eyebrow: {
    color: "#4F7158",
    fontSize: 13,
    fontWeight: "700",
    letterSpacing: 0.5,
  },
  title: { color: "#18351F", fontSize: 30, fontWeight: "800" },
  headerDescription: { color: "#66736A", fontSize: 14, lineHeight: 20 },
  searchContainer: {
    minHeight: 48,
    flexDirection: "row",
    alignItems: "center",
    gap: 9,
    marginTop: 11,
    borderWidth: 1,
    borderColor: "#CAD8CC",
    borderRadius: 14,
    paddingHorizontal: 14,
    backgroundColor: "#FFFFFF",
  },
  searchIcon: { color: "#4F7158", fontSize: 24, lineHeight: 26 },
  searchInput: {
    flex: 1,
    paddingVertical: 11,
    color: "#18351F",
    fontSize: 15,
  },
  clearButtonPressed: { opacity: 0.55 },
  clearButtonText: { color: "#66736A", fontSize: 25, lineHeight: 27 },
  refreshError: { marginTop: 6, color: "#A53A32", fontSize: 13 },
  card: {
    minHeight: 112,
    flexDirection: "row",
    overflow: "hidden",
    borderWidth: 1,
    borderColor: "#DEE7DF",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
  },
  cardImage: { width: 112, minHeight: 112, backgroundColor: "#E8EFE9" },
  imagePlaceholder: { alignItems: "center", justifyContent: "center" },
  imagePlaceholderIcon: { fontSize: 34 },
  cardContent: { flex: 1, justifyContent: "center", gap: 6, padding: 14 },
  cardTitleRow: { flexDirection: "row", alignItems: "center", gap: 8 },
  speciesName: { flex: 1, color: "#18351F", fontSize: 18, fontWeight: "800" },
  scientificName: { color: "#68746B", fontSize: 12, fontStyle: "italic" },
  cardDescription: { color: "#4F7158", fontSize: 12, fontWeight: "600" },
  countBadge: {
    borderRadius: 12,
    paddingHorizontal: 9,
    paddingVertical: 4,
    backgroundColor: "#E4F2E7",
  },
  countBadgeText: { color: "#287A3F", fontSize: 12, fontWeight: "800" },
  emptyState: { flex: 1, alignItems: "center", justifyContent: "center", gap: 8 },
  emptyIcon: { fontSize: 48 },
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
