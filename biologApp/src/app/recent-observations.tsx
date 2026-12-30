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
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import {
  fetchRecentObservations,
  type RecentObservationResponse,
} from "@/api/observations";
import { shouldShowScientificName } from "@/domain/speciesName";
import { formatLocalDateTime } from "@/utils/dateTime";

const RECENT_OBSERVATION_LIMIT = 20;

interface RecentObservationCardProps {
  observation: RecentObservationResponse;
  onPress: () => void;
}

function RecentObservationCard({
  observation,
  onPress,
}: RecentObservationCardProps): React.JSX.Element {
  return (
    <Pressable
      accessibilityLabel={`${observation.speciesName}, ${observation.observerNickname}님의 관찰 상세 보기`}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed ? styles.pressed : null]}
    >
      {observation.representativeImageUrl ? (
        <Image
          accessibilityLabel={`${observation.speciesName} 관찰 사진`}
          source={{ uri: observation.representativeImageUrl }}
          style={styles.cardImage}
        />
      ) : (
        <View style={[styles.cardImage, styles.imagePlaceholder]}>
          <Text style={styles.imagePlaceholderIcon}>🌱</Text>
        </View>
      )}
      <View style={styles.cardContent}>
        <Text numberOfLines={1} style={styles.speciesName}>
          {observation.speciesName}
        </Text>
        {shouldShowScientificName(observation) ? (
          <Text numberOfLines={1} style={styles.scientificName}>
            {observation.scientificName}
          </Text>
        ) : null}
        <Text numberOfLines={1} style={styles.observerName}>
          {observation.observerNickname}님의 관찰
        </Text>
        <Text style={styles.capturedAt}>
          {formatLocalDateTime(observation.capturedAt)}
        </Text>
      </View>
    </Pressable>
  );
}

export default function RecentObservationsScreen(): React.JSX.Element {
  const insets = useSafeAreaInsets();
  const requestVersionRef = useRef<number>(0);
  const [observations, setObservations] = useState<RecentObservationResponse[]>([]);
  const [isInitialLoading, setIsInitialLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);

  const loadObservations = useCallback(async (refreshing: boolean): Promise<void> => {
    const requestVersion: number = ++requestVersionRef.current;
    setError(null);
    if (refreshing) {
      setIsRefreshing(true);
    } else {
      setIsInitialLoading(true);
    }
    try {
      const response = await fetchRecentObservations(RECENT_OBSERVATION_LIMIT);
      if (requestVersion === requestVersionRef.current) {
        setObservations(response.observations);
      }
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : "최근 올라온 기록을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsInitialLoading(false);
        setIsRefreshing(false);
      }
    }
  }, []);

  useFocusEffect(
    useCallback((): (() => void) => {
      void loadObservations(false);
      return (): void => {
        requestVersionRef.current += 1;
      };
    }, [loadObservations]),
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
    paddingBottom: insets.bottom,
  };

  if (isInitialLoading && observations.length === 0) {
    return (
      <View style={[styles.centeredState, screenInsets]}>
        <ActivityIndicator color="#287A3F" size="large" />
        <Text style={styles.stateDescription}>최근 관찰을 확인하고 있어요.</Text>
      </View>
    );
  }

  if (error && observations.length === 0) {
    return (
      <View style={[styles.centeredState, screenInsets]}>
        <Text style={styles.stateTitle}>최근 올라온 기록을 불러오지 못했어요</Text>
        <Text style={styles.stateDescription}>{error}</Text>
        <Pressable
          onPress={() => void loadObservations(false)}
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
        <Text style={styles.topBarTitle}>최근 올라온 기록</Text>
        <View style={styles.topBarSpacer} />
      </View>
      <FlatList
        contentContainerStyle={[
          styles.listContent,
          observations.length === 0 ? styles.emptyListContent : null,
        ]}
        data={observations}
        keyExtractor={(observation: RecentObservationResponse): string =>
          observation.observationId
        }
        ListEmptyComponent={
          <View style={styles.emptyState}>
            <Text style={styles.emptyIcon}>🌱</Text>
            <Text style={styles.stateTitle}>아직 공개된 관찰이 없어요</Text>
            <Text style={styles.stateDescription}>
              새로운 공개된 관찰 기록이 등록되면 이곳에서 확인할 수 있어요.
            </Text>
          </View>
        }
        ListHeaderComponent={
          <View style={styles.header}>
            <Text style={styles.eyebrow}>새로운 발견 기록</Text>
            <Text style={styles.title}>최근 올라온 기록</Text>
            <Text style={styles.headerDescription}>
              탐험가들이 최근 공개한 관찰 기록을 모았어요.
            </Text>
            {error ? <Text style={styles.refreshError}>{error}</Text> : null}
          </View>
        }
        onRefresh={() => void loadObservations(true)}
        refreshing={isRefreshing}
        renderItem={({ item }: { item: RecentObservationResponse }) => (
          <RecentObservationCard
            observation={item}
            onPress={() =>
              router.push({
                pathname: "/observations/[observationId]",
                params: { observationId: item.observationId },
              })
            }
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
  cardContent: { flex: 1, justifyContent: "center", gap: 5, padding: 14 },
  speciesName: { color: "#18351F", fontSize: 18, fontWeight: "800" },
  scientificName: { color: "#68746B", fontSize: 12, fontStyle: "italic" },
  observerName: { color: "#287A3F", fontSize: 12, fontWeight: "700" },
  capturedAt: { color: "#7A877D", fontSize: 12 },
  emptyState: { flex: 1, alignItems: "center", justifyContent: "center", gap: 8 },
  emptyIcon: { fontSize: 48 },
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
