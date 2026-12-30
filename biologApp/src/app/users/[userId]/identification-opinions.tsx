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
  fetchIdentificationOpinions,
  type MyIdentificationOpinionResponse,
  type MyIdentificationOpinionsResponse,
} from "@/api/observations";
import {
  OPTIONAL_AUTHENTICATION_APIS,
  useApiClient,
} from "@/api/useApiClient";
import { IdentificationOpinionActivityItem } from "@/features/profile/components/ProfileActivityItems";
import { IdentificationOpinionDetailModal } from "@/features/community-identification/IdentificationOpinionDetailModal";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { openLogin } from "@/features/auth/navigation";
import { ReportDialog } from "@/features/moderation/ReportDialog";
import { firstRouteParameter } from "@/utils/routeParams";

function mergeEntries(
  current: MyIdentificationOpinionResponse[],
  incoming: MyIdentificationOpinionResponse[],
): MyIdentificationOpinionResponse[] {
  const entriesById = new Map<string, MyIdentificationOpinionResponse>();
  [...current, ...incoming].forEach(
    (entry: MyIdentificationOpinionResponse): void => {
      entriesById.set(entry.opinionId, entry);
    },
  );
  return Array.from(entriesById.values());
}

export default function UserIdentificationOpinionsRoute(): React.JSX.Element {
  const parameters = useLocalSearchParams<{ userId?: string | string[] }>();
  const userIdParameter: string | null = firstRouteParameter(parameters.userId);
  const userId: number = Number(userIdParameter);
  const { requestOptionalAuth } = useApiClient();
  const { accessToken, user } = useAuth();
  const requestVersionRef = useRef<number>(0);
  const loadingMoreRef = useRef<boolean>(false);
  const [data, setData] = useState<MyIdentificationOpinionsResponse | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isLoadingMore, setIsLoadingMore] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [selectedOpinion, setSelectedOpinion] =
    useState<MyIdentificationOpinionResponse | null>(null);
  const [reportingOpinionId, setReportingOpinionId] = useState<string | null>(null);

  const requestOpinions = useCallback(
    (cursor?: string): Promise<MyIdentificationOpinionsResponse> =>
      requestOptionalAuth(
        OPTIONAL_AUTHENTICATION_APIS.userActivityOpinions,
        (accessToken) =>
          fetchIdentificationOpinions(accessToken, userId, cursor),
      ),
    [requestOptionalAuth, userId],
  );

  const load = useCallback(async (): Promise<void> => {
    if (!Number.isInteger(userId) || userId <= 0) {
      setIsLoading(false);
      return;
    }
    const requestVersion = ++requestVersionRef.current;
    loadingMoreRef.current = false;
    setIsLoadingMore(false);
    setIsLoading(true);
    setError(null);
    try {
      const response = await requestOpinions();
      if (requestVersion === requestVersionRef.current) {
        setData(response);
      }
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : "커뮤니티 의견을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsLoading(false);
      }
    }
  }, [requestOpinions, userId]);

  useFocusEffect(
    useCallback((): (() => void) => {
      void load();
      return (): void => {
        requestVersionRef.current += 1;
      };
    }, [load]),
  );

  const loadMore = async (): Promise<void> => {
    if (!data?.nextCursor || isLoading || loadingMoreRef.current) {
      return;
    }
    const requestVersion: number = requestVersionRef.current;
    loadingMoreRef.current = true;
    setIsLoadingMore(true);
    setError(null);
    try {
      const response = await requestOpinions(data.nextCursor);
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
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : "커뮤니티 의견을 더 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        loadingMoreRef.current = false;
        setIsLoadingMore(false);
      }
    }
  };

  if (!Number.isInteger(userId) || userId <= 0) {
    return <Redirect href="/" />;
  }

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
        <Text style={styles.topBarTitle}>커뮤니티 의견</Text>
        <View style={styles.topBarSpacer} />
      </View>
      {isLoading && data === null ? (
        <View style={styles.centeredState}>
          <ActivityIndicator color="#287A3F" size="large" />
        </View>
      ) : error && data === null ? (
        <View style={styles.centeredState}>
          <Text style={styles.stateTitle}>커뮤니티 의견을 불러오지 못했어요</Text>
          <Text style={styles.stateDescription}>{error}</Text>
          <Pressable onPress={() => void load()} style={styles.retryButton}>
            <Text style={styles.retryText}>다시 시도</Text>
          </Pressable>
        </View>
      ) : (
        <FlatList
          contentContainerStyle={[
            styles.listContent,
            data?.entries.length === 0 ? styles.emptyList : null,
          ]}
          data={data?.entries ?? []}
          keyExtractor={(entry: MyIdentificationOpinionResponse): string =>
            entry.opinionId
          }
          ListEmptyComponent={
            <View style={styles.centeredState}>
              <Text style={styles.stateTitle}>아직 등록된 커뮤니티 의견이 없어요</Text>
            </View>
          }
          ListFooterComponent={
            <View style={styles.footer}>
              {error ? <Text style={styles.refreshError}>{error}</Text> : null}
              {data?.nextCursor ? (
                <Pressable
                  disabled={isLoadingMore}
                  onPress={() => void loadMore()}
                  style={styles.moreButton}
                >
                  {isLoadingMore ? (
                    <ActivityIndicator color="#287A3F" size="small" />
                  ) : (
                    <Text style={styles.moreButtonText}>더보기</Text>
                  )}
                </Pressable>
              ) : null}
            </View>
          }
          onRefresh={() => void load()}
          refreshing={isLoading}
          renderItem={({ item }: { item: MyIdentificationOpinionResponse }) => (
            <View style={styles.itemCard}>
              <IdentificationOpinionActivityItem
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
                onReport={user?.id === userId ? undefined : () => {
                  if (!accessToken) {
                    openLogin();
                    return;
                  }
                  setReportingOpinionId(item.opinionId);
                }}
              />
            </View>
          )}
        />
      )}
      <IdentificationOpinionDetailModal
        entry={selectedOpinion}
        onClose={() => setSelectedOpinion(null)}
      />
      {accessToken && reportingOpinionId ? (
        <ReportDialog
          accessToken={accessToken}
          onClose={() => setReportingOpinionId(null)}
          targetId={reportingOpinionId}
          targetLabel="커뮤니티 의견"
          targetType="IDENTIFICATION_OPINION"
          visible
        />
      ) : null}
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
  itemCard: { paddingHorizontal: 14, borderRadius: 14, backgroundColor: "#FFFFFF" },
  footer: { alignItems: "center", gap: 10, paddingVertical: 12 },
  refreshError: { color: "#A53A32", fontSize: 11, textAlign: "center" },
  moreButton: { minWidth: 120, alignItems: "center", paddingVertical: 11 },
  moreButtonText: { color: "#287A3F", fontSize: 13, fontWeight: "800" },
});
