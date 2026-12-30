import { ApiError } from "@/api/client";
import {
  ActivityIndicator,
  Image,
  ScrollView,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from "react-native";
import { useCallback, useRef, useState } from "react";
import { router, useFocusEffect } from "expo-router";
import { SymbolView } from "expo-symbols";

import {
  fetchChallenges,
  selectFeaturedChallenge,
  type ChallengeProgressResponse,
} from "@/api/challenges";
import {
  fetchRecentObservations,
  fetchPublicCatalog,
  type PublicCatalogEntry,
  type RecentObservationResponse,
} from "@/api/observations";
import { fetchUnreadNotificationCount } from "@/api/notifications";
import { shouldShowScientificName } from "@/domain/speciesName";
import { useAppLaunch } from "@/features/app-launch/contexts/AppLaunchContext";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import {
  openLogin,
  useAuthenticationNavigation,
} from "@/features/auth/navigation";
import { formatLocalDateTime } from "@/utils/dateTime";

// 💡 [NEW] ChallengeCard에 사용될 Props 타입
export interface ChallengeData {
  title: string;
  description: string;
  currentCount: number;
  targetCount: number;
  badgeIcon: string;
}

interface RecentObservationCardProps {
  observation: RecentObservationResponse;
  onPress: () => void;
}

function RecentObservationCard({
  observation,
  onPress,
}: RecentObservationCardProps): React.JSX.Element {
  return (
    <TouchableOpacity
      accessibilityLabel={`${observation.speciesName}, ${observation.observerNickname}님의 관찰 상세 보기`}
      accessibilityRole="button"
      activeOpacity={0.72}
      onPress={onPress}
      style={styles.observationCard}
    >
      {observation.representativeImageUrl ? (
        <Image
          accessibilityLabel={`${observation.speciesName} 관찰 사진`}
          source={{ uri: observation.representativeImageUrl }}
          style={styles.cardImg}
        />
      ) : (
        <View style={[styles.cardImg, styles.observationImagePlaceholder]}>
          <Text style={styles.observationImagePlaceholderIcon}>🌱</Text>
        </View>
      )}
      <View style={styles.observationCardContent}>
        <Text numberOfLines={1} style={styles.cardName}>
          {observation.speciesName}
        </Text>
        {shouldShowScientificName(observation) ? (
          <Text numberOfLines={1} style={styles.cardTaxa}>
            {observation.scientificName}
          </Text>
        ) : null}
        <Text numberOfLines={1} style={styles.cardObserver}>
          {observation.observerNickname}
        </Text>
        <Text numberOfLines={1} style={styles.cardTimeText}>
          {formatLocalDateTime(observation.capturedAt)}
        </Text>
      </View>
    </TouchableOpacity>
  );
}

interface CatalogPreviewCardProps {
  entry: PublicCatalogEntry;
  onPress: () => void;
}

function CatalogPreviewCard({
  entry,
  onPress,
}: CatalogPreviewCardProps): React.JSX.Element {
  return (
    <TouchableOpacity
      accessibilityLabel={`${entry.speciesName}, 공개된 관찰 기록 ${entry.observationCount}회, 상세 보기`}
      accessibilityRole="button"
      activeOpacity={0.72}
      onPress={onPress}
      style={styles.catalogPreviewCard}
    >
      {entry.representativeImageUrl ? (
        <Image
          accessibilityLabel={`${entry.speciesName} 대표 사진`}
          source={{ uri: entry.representativeImageUrl }}
          style={styles.catalogPreviewImage}
        />
      ) : (
        <View style={[styles.catalogPreviewImage, styles.catalogImagePlaceholder]}>
          <Text style={styles.catalogImagePlaceholderIcon}>🌿</Text>
        </View>
      )}
      <View style={styles.catalogPreviewContent}>
        <Text numberOfLines={1} style={styles.catalogPreviewName}>
          {entry.speciesName}
        </Text>
        {shouldShowScientificName(entry) ? (
          <Text numberOfLines={1} style={styles.catalogPreviewScientificName}>
            {entry.scientificName}
          </Text>
        ) : null}
        <Text style={styles.catalogPreviewCount}>{entry.observationCount}회 관찰</Text>
      </View>
    </TouchableOpacity>
  );
}

const ChallengeCard = ({
  data,
  onPress,
}: {
  data: ChallengeData;
  onPress: () => void;
}) => {
  const progressPercent = Math.min(
    Math.round((data.currentCount / data.targetCount) * 100),
    100
  );

  return (
    <TouchableOpacity
      accessibilityLabel={`${data.title} 도전과제 보기`}
      accessibilityRole="button"
      activeOpacity={0.78}
      onPress={onPress}
      style={styles.challengeCard}
    >
      <View style={styles.challengeHeader}>
        <View style={styles.challengeContent}>
          <Text style={styles.challengeTitle}>{data.title}</Text>
          <Text style={styles.challengeText}>{data.description}</Text>
        </View>
        <View style={styles.challengeIconBox}>
          <Text style={styles.challengeIcon}>{data.badgeIcon}</Text>
        </View>
      </View>
      <View style={styles.challengeProgress}>
        <Text style={styles.challengeProgressText}>
          {data.currentCount} / {data.targetCount}
        </Text>
        <View style={styles.challengeProgressBarBg}>
          <View
            style={[
              styles.challengeProgressBarFill,
              { width: `${progressPercent}%` },
            ]}
          />
        </View>
      </View>
    </TouchableOpacity>
  );
};

function Home(): React.JSX.Element {
  const { accessToken, isAuthenticated, user } = useAuth();
  const { markInitialHomeReady } = useAppLaunch();
  const { openProtectedRoute } = useAuthenticationNavigation();
  const challengeRequestVersionRef = useRef<number>(0);
  const catalogRequestVersionRef = useRef<number>(0);
  const recentRequestVersionRef = useRef<number>(0);
  const notificationRequestVersionRef = useRef<number>(0);
  const [challengeProgress, setChallengeProgress] =
    useState<ChallengeProgressResponse | null>(null);
  const [catalogEntries, setCatalogEntries] = useState<PublicCatalogEntry[]>([]);
  const [isCatalogLoading, setIsCatalogLoading] = useState<boolean>(true);
  const [catalogError, setCatalogError] = useState<string | null>(null);
  const [recentObservations, setRecentObservations] = useState<
    RecentObservationResponse[]
  >([]);
  const [isRecentLoading, setIsRecentLoading] = useState<boolean>(true);
  const [recentError, setRecentError] = useState<string | null>(null);
  const [unreadNotificationCount, setUnreadNotificationCount] =
    useState<number>(0);

  const loadChallenges = useCallback(async (): Promise<void> => {
    if (!accessToken) {
      setChallengeProgress(null);
      return;
    }
    const requestVersion: number = ++challengeRequestVersionRef.current;
    try {
      const response = await fetchChallenges(accessToken);
      if (requestVersion === challengeRequestVersionRef.current) {
        setChallengeProgress(response);
      }
    } catch {
      if (requestVersion === challengeRequestVersionRef.current) {
        setChallengeProgress(null);
      }
    }
  }, [accessToken]);

  const loadCatalogPreview = useCallback(async (): Promise<void> => {
    const requestVersion: number = ++catalogRequestVersionRef.current;
    setIsCatalogLoading(true);
    setCatalogError(null);
    try {
      const response = await fetchPublicCatalog(5);
      if (requestVersion === catalogRequestVersionRef.current) {
        setCatalogEntries(response.entries);
      }
    } catch (requestError: unknown) {
      if (requestVersion === catalogRequestVersionRef.current) {
        setCatalogError(
          requestError instanceof ApiError
            ? requestError.message
            : "모두의 도감을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === catalogRequestVersionRef.current) {
        setIsCatalogLoading(false);
      }
    }
  }, []);

  const loadRecentPreview = useCallback(async (): Promise<void> => {
    const requestVersion: number = ++recentRequestVersionRef.current;
    setIsRecentLoading(true);
    setRecentError(null);
    try {
      const response = await fetchRecentObservations(5);
      if (requestVersion === recentRequestVersionRef.current) {
        setRecentObservations(response.observations);
      }
    } catch (requestError: unknown) {
      if (requestVersion === recentRequestVersionRef.current) {
        setRecentError(
          requestError instanceof ApiError
            ? requestError.message
            : "최근 올라온 기록을 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === recentRequestVersionRef.current) {
        setIsRecentLoading(false);
      }
    }
  }, []);

  const loadUnreadNotificationCount = useCallback(async (): Promise<void> => {
    if (!accessToken) {
      setUnreadNotificationCount(0);
      return;
    }
    const requestVersion: number = ++notificationRequestVersionRef.current;
    try {
      const response = await fetchUnreadNotificationCount(accessToken);
      if (requestVersion === notificationRequestVersionRef.current) {
        setUnreadNotificationCount(response.unreadCount);
      }
    } catch {
      if (requestVersion === notificationRequestVersionRef.current) {
        setUnreadNotificationCount(0);
      }
    }
  }, [accessToken]);

  useFocusEffect(
    useCallback((): (() => void) => {
      void loadChallenges();
      void loadCatalogPreview();
      void loadRecentPreview();
      void loadUnreadNotificationCount();
      return (): void => {
        challengeRequestVersionRef.current += 1;
        catalogRequestVersionRef.current += 1;
        recentRequestVersionRef.current += 1;
        notificationRequestVersionRef.current += 1;
      };
    }, [
      loadCatalogPreview,
      loadChallenges,
      loadRecentPreview,
      loadUnreadNotificationCount,
    ]),
  );

  const featuredChallenge = challengeProgress
    ? selectFeaturedChallenge(challengeProgress.challenges)
    : null;
  const homeChallenge: ChallengeData = !isAuthenticated
    ? {
        title: "탐험 배지에 도전해보세요",
        description: "로그인하고 관찰과 이름 제안 활동을 기록해보세요.",
        currentCount: 0,
        targetCount: 1,
        badgeIcon: "🏆",
      }
    : featuredChallenge
      ? {
          title: featuredChallenge.title,
          description: featuredChallenge.description,
          currentCount: featuredChallenge.currentCount,
          targetCount: featuredChallenge.targetCount,
          badgeIcon: featuredChallenge.badgeIcon,
        }
      : {
          title: challengeProgress ? "모든 배지를 모았어요!" : "도전과제 확인하기",
          description: challengeProgress
            ? `${challengeProgress.completedCount}개의 탐험 배지를 모두 획득했습니다.`
            : "나의 탐험 진행도와 배지를 확인해보세요.",
          currentCount: challengeProgress?.completedCount ?? 0,
          targetCount: challengeProgress?.totalCount ?? 9,
          badgeIcon: "🏆",
        };
  const handleChallengePress = (): void => {
    openProtectedRoute("challenges");
  };

  return (
    <ScrollView
      contentContainerStyle={styles.container}
      onLayout={markInitialHomeReady}
      showsVerticalScrollIndicator={false}
      style={styles.screen}
    >
      <View style={styles.header}>
        <View style={styles.greetingContainer}>
          <Image
            accessibilityLabel="초록담 로고"
            resizeMode="contain"
            source={require("@/assets/images/brand/chorokdam/04-vertical-logo-large-wordmark.png")}
            style={styles.headerLogo}
          />
          <Text numberOfLines={1} style={styles.greeting}>
            {user ? `반가워요, ${user.nickname}님` : "반가워요, 탐험가님"}
          </Text>
        </View>
        {isAuthenticated ? (
          <View style={styles.headerActions}>
            <TouchableOpacity
              accessibilityLabel={`알림 보기${unreadNotificationCount > 0 ? `, 읽지 않은 알림 ${unreadNotificationCount}개` : ""}`}
              accessibilityRole="button"
              activeOpacity={0.72}
              onPress={() => openProtectedRoute("notifications")}
              style={styles.notificationButton}
            >
              <SymbolView
                name={{
                  ios: unreadNotificationCount > 0 ? "bell.fill" : "bell",
                  android: "notifications",
                  web: "notifications",
                }}
                size={22}
                tintColor="#435B3D"
              />
              {unreadNotificationCount > 0 ? (
                <View style={styles.notificationBadge}>
                  <Text style={styles.notificationBadgeText}>
                    {unreadNotificationCount > 99 ? "99+" : unreadNotificationCount}
                  </Text>
                </View>
              ) : null}
            </TouchableOpacity>
            <TouchableOpacity
              accessibilityLabel="내 프로필 보기"
              accessibilityRole="button"
              activeOpacity={0.72}
              onPress={() => openProtectedRoute("profile")}
              style={styles.profileButton}
            >
              {user?.profilePhotoUrl ? (
                <Image
                  accessibilityIgnoresInvertColors
                  source={{ uri: user.profilePhotoUrl }}
                  style={styles.profileImage}
                />
              ) : (
                <SymbolView
                  name={{
                    ios: "person.crop.circle",
                    android: "account_circle",
                    web: "account_circle",
                  }}
                  size={24}
                  tintColor="#435B3D"
                />
              )}
            </TouchableOpacity>
          </View>
        ) : (
          <TouchableOpacity
            accessibilityLabel="로그인하기"
            accessibilityRole="button"
            activeOpacity={0.72}
            onPress={() => openLogin()}
            style={styles.loginButton}
          >
            <Text style={styles.loginButtonText}>로그인</Text>
          </TouchableOpacity>
        )}
      </View>

      <TouchableOpacity
        accessibilityLabel="식물 기록하기"
        accessibilityRole="button"
        activeOpacity={0.86}
        onPress={() => openProtectedRoute("identify")}
        style={styles.heroCard}
      >
        <View style={styles.heroDecoration} />
        <Text style={styles.heroEyebrow}>오늘의 초록을 남겨보세요</Text>
        <Text style={styles.heroTitle}>오늘은 어떤 식물을{"\n"}만났나요?</Text>
        <View style={styles.heroAction}>
          <SymbolView
            name={{
              ios: "camera.fill",
              android: "photo_camera",
              web: "photo_camera",
            }}
            size={18}
            tintColor="#435B3D"
          />
          <Text style={styles.heroActionText}>식물 기록하기</Text>
        </View>
      </TouchableOpacity>

      <View style={styles.section}>
        <View style={styles.sectionHeader}>
          <Text style={styles.sectionTitle}>나의 탐험</Text>
          <TouchableOpacity
            accessibilityLabel="나의 탐험 전체보기"
            accessibilityRole="button"
            onPress={handleChallengePress}
            style={styles.moreButton}
          >
            <Text style={styles.moreButtonText}>전체보기</Text>
            <SymbolView
              name={{ ios: "chevron.right", android: "chevron_right", web: "chevron_right" }}
              size={14}
              tintColor="#718074"
            />
          </TouchableOpacity>
        </View>
        <ChallengeCard
          data={homeChallenge}
          onPress={handleChallengePress}
        />
      </View>

      <View style={styles.section}>
        <View style={styles.sectionHeader}>
          <Text style={styles.sectionTitle}>최근 올라온 기록</Text>
          <TouchableOpacity
            accessibilityLabel="최근 올라온 기록 전체보기"
            accessibilityRole="button"
            onPress={() => router.push("/recent-observations")}
            style={styles.moreButton}
          >
            <Text style={styles.moreButtonText}>전체보기</Text>
            <SymbolView
              name={{ ios: "chevron.right", android: "chevron_right", web: "chevron_right" }}
              size={14}
              tintColor="#718074"
            />
          </TouchableOpacity>
        </View>
        {isRecentLoading && recentObservations.length === 0 ? (
          <View style={styles.recentState}>
            <ActivityIndicator color="#435B3D" size="small" />
            <Text style={styles.recentStateText}>최근 관찰을 확인하고 있어요.</Text>
          </View>
        ) : recentError && recentObservations.length === 0 ? (
          <View style={styles.recentState}>
            <Text style={styles.recentErrorText}>{recentError}</Text>
            <TouchableOpacity
              accessibilityRole="button"
              onPress={() => void loadRecentPreview()}
              style={styles.recentRetryButton}
            >
              <Text style={styles.recentRetryButtonText}>다시 시도</Text>
            </TouchableOpacity>
          </View>
        ) : recentObservations.length === 0 ? (
          <View style={styles.recentState}>
            <Text style={styles.recentStateText}>아직 공개된 관찰이 없어요.</Text>
          </View>
        ) : (
          <ScrollView
            contentContainerStyle={styles.observationCards}
            horizontal
            showsHorizontalScrollIndicator={false}
          >
            {recentObservations.map((observation: RecentObservationResponse) => (
              <RecentObservationCard
                key={observation.observationId}
                observation={observation}
                onPress={() =>
                  router.push({
                    pathname: "/observations/[observationId]",
                    params: { observationId: observation.observationId },
                  })
                }
              />
            ))}
          </ScrollView>
        )}
      </View>

      <View style={styles.section}>
        <View style={styles.sectionHeader}>
          <Text style={styles.sectionTitle}>모두의 도감</Text>
          <TouchableOpacity
            accessibilityLabel="모두의 도감 둘러보기"
            accessibilityRole="button"
            onPress={() => router.push("/catalog")}
            style={styles.moreButton}
          >
            <Text style={styles.moreButtonText}>둘러보기</Text>
            <SymbolView
              name={{ ios: "chevron.right", android: "chevron_right", web: "chevron_right" }}
              size={14}
              tintColor="#718074"
            />
          </TouchableOpacity>
        </View>
        {isCatalogLoading && catalogEntries.length === 0 ? (
          <View style={styles.catalogState}>
            <ActivityIndicator color="#435B3D" size="small" />
            <Text style={styles.catalogStateText}>공개된 식물을 모으고 있어요.</Text>
          </View>
        ) : catalogError && catalogEntries.length === 0 ? (
          <View style={styles.catalogState}>
            <Text style={styles.catalogErrorText}>{catalogError}</Text>
            <TouchableOpacity
              accessibilityRole="button"
              onPress={() => void loadCatalogPreview()}
              style={styles.catalogRetryButton}
            >
              <Text style={styles.catalogRetryButtonText}>다시 시도</Text>
            </TouchableOpacity>
          </View>
        ) : catalogEntries.length === 0 ? (
          <View style={styles.catalogState}>
            <Text style={styles.catalogStateText}>아직 공개된 식물이 없어요.</Text>
          </View>
        ) : (
          <ScrollView
            contentContainerStyle={styles.catalogPreviewCards}
            horizontal
            showsHorizontalScrollIndicator={false}
          >
            {catalogEntries.map((entry: PublicCatalogEntry) => (
              <CatalogPreviewCard
                entry={entry}
                key={entry.scientificName.trim().toLowerCase()}
                onPress={() => {
                  router.push({
                    pathname: "/species/[scientificName]",
                    params: { scientificName: entry.scientificName },
                  });
                }}
              />
            ))}
          </ScrollView>
        )}
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: "#EEF3ED" },
  container: {
    flexGrow: 1,
    alignItems: "center",
    backgroundColor: "#EEF3ED",
    gap: 20,
    paddingHorizontal: 20,
    paddingTop: 16,
    paddingBottom: 32,
  },
  header: {
    width: "100%",
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  greetingContainer: {
    flex: 1,
    flexDirection: "row",
    alignItems: "center",
    gap: 10,
  },
  headerLogo: {
    width: 40,
    height: 48,
  },
  greeting: {
    flexShrink: 1,
    fontSize: 16,
    fontWeight: "700",
    color: "#1D281E",
  },
  headerActions: { flexDirection: "row", alignItems: "center", gap: 8 },
  notificationButton: {
    width: 42,
    height: 42,
    alignItems: "center",
    justifyContent: "center",
    borderRadius: 21,
    borderWidth: 1,
    borderColor: "#DCE5DC",
    backgroundColor: "#FFFFFF",
  },
  notificationBadge: {
    position: "absolute",
    top: -3,
    right: -5,
    minWidth: 18,
    height: 18,
    alignItems: "center",
    justifyContent: "center",
    borderRadius: 9,
    borderWidth: 2,
    borderColor: "#EEF3ED",
    backgroundColor: "#D9433C",
    paddingHorizontal: 3,
  },
  notificationBadgeText: {
    color: "#FFFFFF",
    fontSize: 9,
    fontWeight: "800",
  },
  profileButton: {
    width: 42,
    height: 42,
    alignItems: "center",
    justifyContent: "center",
    overflow: "hidden",
    borderRadius: 21,
    borderWidth: 1,
    borderColor: "#DCE5DC",
    backgroundColor: "#FFFFFF",
  },
  profileImage: {
    width: "100%",
    height: "100%",
  },
  loginButton: {
    minHeight: 38,
    justifyContent: "center",
    borderWidth: 1,
    borderColor: "#DCE5DC",
    borderRadius: 10,
    backgroundColor: "#FFFFFF",
    paddingHorizontal: 14,
  },
  loginButtonText: {
    color: "#435B3D",
    fontSize: 13,
    fontWeight: "700",
  },
  heroCard: {
    width: "100%",
    minHeight: 190,
    overflow: "hidden",
    alignItems: "flex-start",
    borderRadius: 20,
    backgroundColor: "#435B3D",
    padding: 20,
  },
  heroDecoration: {
    position: "absolute",
    right: -28,
    bottom: -72,
    width: 164,
    height: 164,
    borderRadius: 82,
    backgroundColor: "rgba(255, 255, 255, 0.08)",
  },
  heroEyebrow: {
    marginBottom: 7,
    color: "#DDE7D9",
    fontSize: 12,
    fontWeight: "600",
  },
  heroTitle: {
    marginBottom: 16,
    color: "#FFFFFF",
    fontSize: 23,
    fontWeight: "800",
    lineHeight: 31,
  },
  heroAction: {
    minHeight: 44,
    flexDirection: "row",
    alignItems: "center",
    gap: 8,
    borderRadius: 12,
    backgroundColor: "#FFFFFF",
    paddingHorizontal: 15,
  },
  heroActionText: {
    color: "#30482C",
    fontSize: 14,
    fontWeight: "800",
  },
  section: {
    width: "100%",
    gap: 10,
    borderWidth: 1,
    borderColor: "#E0E6E0",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
    padding: 16,
  },
  sectionHeader: {
    minHeight: 36,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  sectionTitle: {
    color: "#1D281E",
    fontSize: 16,
    fontWeight: "800",
  },
  moreButton: {
    minHeight: 36,
    flexDirection: "row",
    alignItems: "center",
    gap: 2,
    paddingLeft: 10,
  },
  moreButtonText: {
    color: "#718074",
    fontSize: 12,
    fontWeight: "600",
  },

  observationCards: {
    flexDirection: "row",
    gap: 10,
  },
  recentState: {
    minHeight: 92,
    alignItems: "center",
    justifyContent: "center",
    gap: 8,
    borderRadius: 14,
    backgroundColor: "#FFFFFF",
  },
  recentStateText: { color: "#66736A", fontSize: 12 },
  recentErrorText: { color: "#A53A32", fontSize: 12, textAlign: "center" },
  recentRetryButton: {
    borderRadius: 9,
    paddingHorizontal: 12,
    paddingVertical: 7,
    backgroundColor: "#E3F1E6",
  },
  recentRetryButtonText: { color: "#287A3F", fontSize: 11, fontWeight: "800" },
  catalogPreviewCards: { flexDirection: "row", gap: 8 },
  catalogPreviewCard: {
    width: 140,
    overflow: "hidden",
    borderWidth: 1,
    borderColor: "#DEE7DF",
    borderRadius: 14,
    backgroundColor: "#FFFFFF",
  },
  catalogPreviewImage: { width: "100%", height: 76, backgroundColor: "#DCE9D8" },
  catalogImagePlaceholder: { alignItems: "center", justifyContent: "center" },
  catalogImagePlaceholderIcon: { fontSize: 28 },
  catalogPreviewContent: { gap: 2, padding: 9 },
  catalogPreviewName: { color: "#18351F", fontSize: 13, fontWeight: "800" },
  catalogPreviewScientificName: {
    color: "#68746B",
    fontSize: 10,
    fontStyle: "italic",
  },
  catalogPreviewCount: { color: "#66736A", fontSize: 10, fontWeight: "700" },
  catalogState: {
    minHeight: 92,
    alignItems: "center",
    justifyContent: "center",
    gap: 8,
    borderRadius: 14,
    backgroundColor: "#FFFFFF",
  },
  catalogStateText: { color: "#66736A", fontSize: 12 },
  catalogErrorText: { color: "#A53A32", fontSize: 12, textAlign: "center" },
  catalogRetryButton: {
    borderRadius: 9,
    paddingHorizontal: 12,
    paddingVertical: 7,
    backgroundColor: "#E3F1E6",
  },
  catalogRetryButtonText: { color: "#287A3F", fontSize: 11, fontWeight: "800" },
  observationCard: {
    width: 140,
    overflow: "hidden",
    borderRadius: 14,
    backgroundColor: "#FFFFFF",
  },
  cardImg: {
    width: "100%",
    height: 92,
    backgroundColor: "#E8EFE9",
  },
  observationImagePlaceholder: {
    alignItems: "center",
    justifyContent: "center",
  },
  observationImagePlaceholderIcon: { fontSize: 34 },
  observationCardContent: { gap: 3, padding: 10 },
  cardName: {
    color: "#18351F",
    fontSize: 14,
    fontWeight: "800",
  },
  cardTaxa: {
    color: "#68746B",
    fontSize: 10,
    fontStyle: "italic",
  },
  cardObserver: { color: "#287A3F", fontSize: 11, fontWeight: "700" },
  cardTimeText: { color: "#777", fontSize: 10 },
  challengeCard: {
    width: "100%",
    borderWidth: 1,
    borderColor: "#C9DBEC",
    borderRadius: 16,
    backgroundColor: "#F2F7FC",
    padding: 15,
    gap: 11,
  },
  challengeHeader: {
    flexDirection: "row",
    alignItems: "center",
    gap: 12,
  },
  challengeIconBox: {
    width: 44,
    height: 44,
    borderRadius: 14,
    backgroundColor: "#F9E6D1",
    justifyContent: "center",
    alignItems: "center",
  },
  challengeIcon: {
    fontSize: 22,
  },
  challengeContent: {
    flex: 1,
    gap: 3,
  },
  challengeTitle: {
    fontSize: 14,
    fontWeight: "800",
    color: "#1D281E",
  },
  challengeText: {
    fontSize: 12,
    color: "#718074",
  },
  challengeProgress: {
    gap: 4,
  },
  challengeProgressText: {
    fontSize: 11,
    fontWeight: "800",
    color: "#435B3D",
    textAlign: "right",
  },
  challengeProgressBarBg: {
    width: "100%",
    height: 7,
    backgroundColor: "#DCE9D8",
    borderRadius: 4,
    overflow: "hidden",
  },
  challengeProgressBarFill: {
    height: "100%",
    backgroundColor: "#435B3D",
    borderRadius: 4,
  },
});

export default Home;
