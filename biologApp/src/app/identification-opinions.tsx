import { router, useFocusEffect } from "expo-router";
import { useCallback, useRef, useState } from "react";
import {
  ActivityIndicator,
  FlatList,
  type GestureResponderEvent,
  Image,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import { ApiError } from "@/api/client";
import {
  fetchIdentificationOpinions,
  type MyIdentificationOpinionResponse,
  type MyIdentificationOpinionsResponse,
} from "@/api/observations";
import { shouldShowScientificName } from "@/domain/speciesName";
import { IdentificationOpinionDetailModal } from "@/features/community-identification/IdentificationOpinionDetailModal";
import { ObservationAvailabilityBadges } from "@/features/community-identification/ObservationAvailabilityBadges";
import { AuthenticationGuard } from "@/features/auth/components/AuthenticationGuard";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { formatLocalDateTime } from "@/utils/dateTime";

function mergeEntries(
  current: MyIdentificationOpinionResponse[],
  next: MyIdentificationOpinionResponse[],
): MyIdentificationOpinionResponse[] {
  const byId = new Map<string, MyIdentificationOpinionResponse>();
  [...current, ...next].forEach(
    (entry: MyIdentificationOpinionResponse): void => {
      byId.set(entry.opinionId, entry);
    },
  );
  return Array.from(byId.values());
}

interface OpinionCardProps {
  entry: MyIdentificationOpinionResponse;
  onPress: () => void;
  onShowFullOpinion: () => void;
}

function OpinionCard({
  entry,
  onPress,
  onShowFullOpinion,
}: OpinionCardProps): React.JSX.Element {
  const handleShowFullOpinion = (event: GestureResponderEvent): void => {
    event.stopPropagation();
    onShowFullOpinion();
  };

  return (
    <Pressable
      accessibilityLabel={`${entry.observationSpeciesName} 관찰 상세 보기`}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed ? styles.pressed : null]}
    >
      <View style={styles.observationSection}>
        {entry.observationImageUrl ? (
          <Image
            accessibilityLabel={`${entry.observationSpeciesName} 관찰 사진`}
            source={{ uri: entry.observationImageUrl }}
            style={styles.thumbnail}
          />
        ) : (
          <View style={[styles.thumbnail, styles.imagePlaceholder]}>
            <Text style={styles.imagePlaceholderIcon}>🌿</Text>
          </View>
        )}
        <View style={styles.observationContent}>
          <View style={styles.observationHeader}>
            <Text style={styles.eyebrow}>관찰</Text>
            <ObservationAvailabilityBadges
              isDeleted={entry.observationDeleted}
              isInvisible={entry.observationInvisible}
            />
          </View>
          <Text numberOfLines={1} style={styles.observationName}>
            {entry.observationSpeciesName}
          </Text>
          {shouldShowScientificName({
            speciesName: entry.observationSpeciesName,
            scientificName: entry.observationScientificName,
          }) ? (
            <Text numberOfLines={1} style={styles.scientificName}>
              {entry.observationScientificName}
            </Text>
          ) : null}
          <Text numberOfLines={1} style={styles.observationMeta}>
            {entry.observerNickname} · {formatLocalDateTime(entry.capturedAt)}
          </Text>
        </View>
      </View>

      <View style={styles.divider} />

      <View style={styles.opinionSection}>
        <View style={styles.opinionHeader}>
          <View style={styles.opinionNames}>
            <Text style={styles.eyebrow}>내 의견</Text>
            <Text numberOfLines={1} style={styles.opinionName}>
              {entry.opinionSpeciesName}
            </Text>
            {shouldShowScientificName({
              speciesName: entry.opinionSpeciesName,
              scientificName: entry.opinionScientificName,
            }) ? (
              <Text numberOfLines={1} style={styles.scientificName}>
                {entry.opinionScientificName}
              </Text>
            ) : null}
          </View>
          <Text style={styles.detailArrow}>›</Text>
        </View>
        {entry.description ? (
          <Text numberOfLines={3} style={styles.description}>
            {entry.description}
          </Text>
        ) : (
          <Text style={styles.emptyDescription}>이 식물이라고 생각한 이유를 작성하지 않았어요.</Text>
        )}
        {entry.description ? (
          <Pressable
            accessibilityLabel={`${entry.opinionSpeciesName} 커뮤니티 의견 전체 보기`}
            accessibilityRole="button"
            onPress={handleShowFullOpinion}
            style={({ pressed }) => [
              styles.fullOpinionButton,
              pressed ? styles.pressed : null,
            ]}
          >
            <Text style={styles.fullOpinionButtonText}>의견 전체 보기</Text>
          </Pressable>
        ) : null}
        <Text style={styles.timestamp}>
          {formatLocalDateTime(entry.createdAt)}
          {entry.edited
            ? ` · 수정됨 ${formatLocalDateTime(entry.updatedAt)}`
            : ""}
        </Text>
      </View>
    </Pressable>
  );
}

export default function IdentificationOpinionsScreen(): React.JSX.Element {
  const insets = useSafeAreaInsets();
  const {
    accessToken,
    invalidateSession,
    isAuthenticated,
    isLoading: isAuthLoading,
    user,
  } = useAuth();
  const requestVersionRef = useRef<number>(0);
  const loadingMoreRef = useRef<boolean>(false);
  const [data, setData] = useState<MyIdentificationOpinionsResponse | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isLoadingMore, setIsLoadingMore] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [selectedOpinion, setSelectedOpinion] =
    useState<MyIdentificationOpinionResponse | null>(null);

  const handleRequestError = useCallback(
    async (requestError: unknown, fallback: string): Promise<void> => {
      if (
        requestError instanceof ApiError &&
        requestError.status === 401
      ) {
        if (accessToken) {
          await invalidateSession(accessToken);
        }
        return;
      }
      setError(requestError instanceof ApiError ? requestError.message : fallback);
    },
    [accessToken, invalidateSession],
  );

  const load = useCallback(async (): Promise<void> => {
    if (!accessToken || !user) {
      setIsLoading(false);
      return;
    }
    const requestVersion = ++requestVersionRef.current;
    loadingMoreRef.current = false;
    setIsLoadingMore(false);
    setIsLoading(true);
    setError(null);
    try {
      const response = await fetchIdentificationOpinions(accessToken, user.id);
      if (requestVersion === requestVersionRef.current) {
        setData(response);
      }
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        await handleRequestError(requestError, "내 의견을 불러오지 못했습니다.");
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsLoading(false);
      }
    }
  }, [accessToken, handleRequestError, user]);

  useFocusEffect(
    useCallback((): (() => void) => {
      void load();
      return (): void => {
        requestVersionRef.current += 1;
      };
    }, [load]),
  );

  const loadMore = async (): Promise<void> => {
    if (!accessToken || !user || !data?.nextCursor || isLoading || loadingMoreRef.current) {
      return;
    }
    const requestVersion: number = requestVersionRef.current;
    loadingMoreRef.current = true;
    setIsLoadingMore(true);
    setError(null);
    try {
      const response = await fetchIdentificationOpinions(
        accessToken,
        user.id,
        data.nextCursor,
      );
      if (requestVersion !== requestVersionRef.current) {
        return;
      }
      setData((current: MyIdentificationOpinionsResponse | null) =>
        current
          ? {
              entries: mergeEntries(current.entries, response.entries),
              nextCursor: response.nextCursor,
            }
          : response,
      );
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        await handleRequestError(requestError, "내 의견을 더 불러오지 못했습니다.");
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        loadingMoreRef.current = false;
        setIsLoadingMore(false);
      }
    }
  };

  const goBack = (): void => {
    if (router.canGoBack()) {
      router.back();
    } else {
      router.replace("/(tabs)/collection");
    }
  };

  if (isAuthLoading) {
    return (
      <View style={styles.centeredState}>
        <ActivityIndicator color="#287A3F" size="large" />
      </View>
    );
  }

  if (!isAuthenticated || !user) {
    return <AuthenticationGuard returnTo="identification-opinions" />;
  }

  return (
    <View
      style={[
        styles.container,
        {
          paddingTop: insets.top,
          paddingLeft: insets.left,
          paddingRight: insets.right,
          paddingBottom: insets.bottom,
        },
      ]}
    >
      <View style={styles.topBar}>
        <Pressable
          accessibilityLabel="이전 화면으로 돌아가기"
          accessibilityRole="button"
          onPress={goBack}
          style={({ pressed }) => [
            styles.backButton,
            pressed ? styles.pressed : null,
          ]}
        >
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text style={styles.topBarTitle}>내 의견</Text>
        <View style={styles.topBarSpacer} />
      </View>

      {isLoading && data === null ? (
        <View style={styles.centeredState}>
          <ActivityIndicator color="#287A3F" size="large" />
          <Text style={styles.stateDescription}>내 의견을 모으고 있어요.</Text>
        </View>
      ) : error && data === null ? (
        <View style={styles.centeredState}>
          <Text style={styles.stateTitle}>내 의견을 불러오지 못했어요</Text>
          <Text style={styles.stateDescription}>{error}</Text>
          <Pressable onPress={() => void load()} style={styles.primaryButton}>
            <Text style={styles.primaryButtonText}>다시 시도</Text>
          </Pressable>
        </View>
      ) : (
        <FlatList
          contentContainerStyle={[
            styles.listContent,
            data?.entries.length === 0 ? styles.emptyListContent : null,
          ]}
          data={data?.entries ?? []}
          keyExtractor={(entry: MyIdentificationOpinionResponse): string =>
            entry.opinionId
          }
          ListEmptyComponent={
            <View style={styles.emptyState}>
              <Text style={styles.emptyIcon}>🔎</Text>
              <Text style={styles.stateTitle}>아직 남긴 의견이 없어요</Text>
              <Text style={styles.stateDescription}>
                다른 사람의 관찰에서 커뮤니티 의견을 남기면 이곳에 모아볼 수
                있어요.
              </Text>
            </View>
          }
          ListFooterComponent={
            <View style={styles.footer}>
              {error ? <Text style={styles.errorText}>{error}</Text> : null}
              {data?.nextCursor ? (
                <Pressable
                  disabled={isLoadingMore}
                  onPress={() => void loadMore()}
                  style={styles.moreButton}
                >
                  {isLoadingMore ? (
                    <ActivityIndicator color="#287A3F" size="small" />
                  ) : (
                    <Text style={styles.moreButtonText}>의견 더보기</Text>
                  )}
                </Pressable>
              ) : null}
            </View>
          }
          onRefresh={() => void load()}
          refreshing={isLoading}
          renderItem={({ item }: { item: MyIdentificationOpinionResponse }) => (
            <OpinionCard
              entry={item}
              onPress={() =>
                router.push({
                  pathname: "/observations/[observationId]",
                  params: {
                    observationId: item.observationId,
                    opinionId: item.opinionId,
                  },
                })
              }
              onShowFullOpinion={() => setSelectedOpinion(item)}
            />
          )}
        />
      )}
      <IdentificationOpinionDetailModal
        entry={selectedOpinion}
        onClose={() => setSelectedOpinion(null)}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#F3F6F3" },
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
  centeredState: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: 12,
    paddingHorizontal: 28,
    backgroundColor: "#F3F6F3",
  },
  listContent: { padding: 20, gap: 14 },
  emptyListContent: { flexGrow: 1 },
  card: {
    overflow: "hidden",
    borderWidth: 1,
    borderColor: "#DCE7DE",
    borderRadius: 18,
    backgroundColor: "#FFFFFF",
  },
  pressed: { opacity: 0.6 },
  observationSection: { flexDirection: "row", minHeight: 112 },
  thumbnail: { width: 112, minHeight: 112, backgroundColor: "#E8EFE9" },
  imagePlaceholder: { alignItems: "center", justifyContent: "center" },
  imagePlaceholderIcon: { fontSize: 34 },
  observationContent: { flex: 1, justifyContent: "center", gap: 4, padding: 14 },
  observationHeader: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: 8,
  },
  eyebrow: {
    color: "#4F7158",
    fontSize: 11,
    fontWeight: "800",
    letterSpacing: 0.3,
  },
  observationName: { color: "#18351F", fontSize: 17, fontWeight: "800" },
  scientificName: { color: "#718077", fontSize: 11, fontStyle: "italic" },
  observationMeta: { color: "#66736A", fontSize: 11, lineHeight: 16 },
  divider: { height: 1, backgroundColor: "#E7EDE8" },
  opinionSection: { gap: 9, padding: 16, backgroundColor: "#F8FCF9" },
  opinionHeader: { flexDirection: "row", alignItems: "center", gap: 12 },
  opinionNames: { flex: 1, gap: 3 },
  opinionName: { color: "#287A3F", fontSize: 17, fontWeight: "800" },
  detailArrow: { color: "#5D8467", fontSize: 28, lineHeight: 30 },
  description: { color: "#394B3D", fontSize: 13, lineHeight: 20 },
  emptyDescription: { color: "#849087", fontSize: 12, fontStyle: "italic" },
  fullOpinionButton: { alignSelf: "flex-start", paddingVertical: 3 },
  fullOpinionButtonText: { color: "#287A3F", fontSize: 12, fontWeight: "800" },
  timestamp: { color: "#849087", fontSize: 10, lineHeight: 15 },
  emptyState: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: 10,
    paddingHorizontal: 24,
    paddingBottom: 80,
  },
  emptyIcon: { fontSize: 48 },
  stateTitle: { color: "#18351F", fontSize: 19, fontWeight: "800" },
  stateDescription: {
    color: "#66736A",
    fontSize: 14,
    lineHeight: 21,
    textAlign: "center",
  },
  primaryButton: {
    marginTop: 6,
    borderRadius: 12,
    paddingHorizontal: 20,
    paddingVertical: 12,
    backgroundColor: "#287A3F",
  },
  primaryButtonText: { color: "#FFFFFF", fontWeight: "700" },
  footer: { alignItems: "center", gap: 10, paddingTop: 2 },
  errorText: { color: "#A53A32", fontSize: 12, textAlign: "center" },
  moreButton: {
    minWidth: 132,
    minHeight: 42,
    alignItems: "center",
    justifyContent: "center",
    borderWidth: 1,
    borderColor: "#BFD2C3",
    borderRadius: 12,
    paddingHorizontal: 18,
    backgroundColor: "#FFFFFF",
  },
  moreButtonText: { color: "#287A3F", fontSize: 13, fontWeight: "800" },
});
