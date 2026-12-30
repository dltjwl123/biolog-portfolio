import { router, useFocusEffect } from "expo-router";
import { useCallback, useRef, useState } from "react";
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import {
  fetchChallenges,
  type ChallengeCategory,
  type ChallengeProgressResponse,
  type ChallengeResponse,
} from "@/api/challenges";
import { ApiError } from "@/api/client";
import { AuthenticationGuard } from "@/features/auth/components/AuthenticationGuard";
import { useAuth } from "@/features/auth/contexts/AuthContext";

const CATEGORY_LABELS: Record<ChallengeCategory, string> = {
  observation: "관찰 기록",
  species: "새로운 종",
  community_identification: "커뮤니티 의견",
};

function ChallengeCard({ challenge }: { challenge: ChallengeResponse }): React.JSX.Element {
  const completed = challenge.unlockedAt !== null;
  const progressPercent = Math.min(
    (challenge.currentCount / challenge.targetCount) * 100,
    100,
  );
  return (
    <View style={[styles.challengeCard, completed ? styles.completedCard : null]}>
      <View style={[styles.badge, completed ? styles.completedBadge : null]}>
        <Text style={styles.badgeIcon}>{challenge.badgeIcon}</Text>
      </View>
      <View style={styles.challengeContent}>
        <View style={styles.challengeTitleRow}>
          <Text style={styles.challengeTitle}>{challenge.title}</Text>
          <Text style={[styles.status, completed ? styles.completedStatus : null]}>
            {completed ? "완료" : `${challenge.currentCount}/${challenge.targetCount}`}
          </Text>
        </View>
        <Text style={styles.challengeDescription}>{challenge.description}</Text>
        <View style={styles.progressTrack}>
          <View
            style={[
              styles.progressFill,
              completed ? styles.completedProgress : null,
              { width: `${progressPercent}%` },
            ]}
          />
        </View>
      </View>
    </View>
  );
}

export default function ChallengesScreen(): React.JSX.Element {
  const insets = useSafeAreaInsets();
  const { accessToken, invalidateSession, isAuthenticated, isLoading: isAuthLoading } =
    useAuth();
  const requestVersionRef = useRef<number>(0);
  const [progress, setProgress] = useState<ChallengeProgressResponse | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async (): Promise<void> => {
    if (!accessToken) {
      setIsLoading(false);
      return;
    }
    const requestVersion = ++requestVersionRef.current;
    setIsLoading(true);
    setError(null);
    try {
      const response = await fetchChallenges(accessToken);
      if (requestVersion === requestVersionRef.current) {
        setProgress(response);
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
          : "도전과제를 불러오지 못했습니다.",
      );
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsLoading(false);
      }
    }
  }, [accessToken, invalidateSession]);

  useFocusEffect(
    useCallback((): (() => void) => {
      void load();
      return (): void => {
        requestVersionRef.current += 1;
      };
    }, [load]),
  );

  if (isAuthLoading) {
    return <View style={styles.centered}><ActivityIndicator color="#287A3F" size="large" /></View>;
  }
  if (!isAuthenticated) {
    return <AuthenticationGuard returnTo="challenges" />;
  }
  if (isLoading && progress === null) {
    return (
      <View style={styles.centered}>
        <ActivityIndicator color="#287A3F" size="large" />
        <Text style={styles.stateDescription}>탐험 기록을 살펴보고 있어요.</Text>
      </View>
    );
  }
  if (error && progress === null) {
    return (
      <View style={styles.centered}>
        <Text style={styles.stateTitle}>도전과제를 불러오지 못했어요</Text>
        <Text style={styles.stateDescription}>{error}</Text>
        <Pressable onPress={() => void load()} style={styles.retryButton}>
          <Text style={styles.retryButtonText}>다시 시도</Text>
        </Pressable>
      </View>
    );
  }

  const challengeProgress = progress ?? { completedCount: 0, totalCount: 9, challenges: [] };
  const overallPercent = challengeProgress.totalCount === 0
    ? 0
    : (challengeProgress.completedCount / challengeProgress.totalCount) * 100;

  return (
    <View style={styles.container}>
      <View
        style={[
          styles.header,
          { height: 56 + insets.top, paddingTop: insets.top },
        ]}
      >
        <Pressable accessibilityRole="button" onPress={() => router.back()} style={styles.backButton}>
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text style={styles.headerTitle}>도전과제</Text>
        <View style={styles.backButton} />
      </View>
      <ScrollView
        contentContainerStyle={[
          styles.content,
          { paddingBottom: 40 + insets.bottom },
        ]}
      >
        <View style={styles.summaryCard}>
          <Text style={styles.summaryEyebrow}>탐험 배지</Text>
          <Text style={styles.summaryTitle}>
            {challengeProgress.completedCount} / {challengeProgress.totalCount} 완료
          </Text>
          <View style={styles.summaryTrack}>
            <View style={[styles.summaryFill, { width: `${overallPercent}%` }]} />
          </View>
          <Text style={styles.summaryDescription}>
            관찰하고 서로의 발견을 도우며 모든 배지를 모아보세요.
          </Text>
        </View>
        {(Object.keys(CATEGORY_LABELS) as ChallengeCategory[]).map(
          (category: ChallengeCategory) => (
            <View key={category} style={styles.section}>
              <Text style={styles.sectionTitle}>{CATEGORY_LABELS[category]}</Text>
              <View style={styles.challengeList}>
                {challengeProgress.challenges
                  .filter((challenge: ChallengeResponse) => challenge.category === category)
                  .map((challenge: ChallengeResponse) => (
                    <ChallengeCard challenge={challenge} key={challenge.code} />
                  ))}
              </View>
            </View>
          ),
        )}
        {error ? <Text style={styles.refreshError}>{error}</Text> : null}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#F3F6F3" },
  header: {
    height: 56,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    paddingHorizontal: 16,
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: "#DCE5DD",
    backgroundColor: "#FFFFFF",
  },
  backButton: { width: 44, height: 44, alignItems: "center", justifyContent: "center" },
  backButtonText: { color: "#263B2C", fontSize: 34, lineHeight: 38 },
  headerTitle: { color: "#1E2A20", fontSize: 18, fontWeight: "800" },
  content: { padding: 20, paddingBottom: 40 },
  summaryCard: { padding: 22, borderRadius: 22, backgroundColor: "#215F36" },
  summaryEyebrow: { color: "#BDE4C7", fontSize: 13, fontWeight: "700" },
  summaryTitle: { marginTop: 5, color: "#FFFFFF", fontSize: 26, fontWeight: "800" },
  summaryTrack: { height: 9, marginTop: 18, overflow: "hidden", borderRadius: 5, backgroundColor: "#467957" },
  summaryFill: { height: "100%", borderRadius: 5, backgroundColor: "#A9E5B7" },
  summaryDescription: { marginTop: 14, color: "#E1F2E5", fontSize: 14, lineHeight: 21 },
  section: { marginTop: 28 },
  sectionTitle: { color: "#24362A", fontSize: 18, fontWeight: "800" },
  challengeList: { marginTop: 12, gap: 12 },
  challengeCard: { flexDirection: "row", padding: 16, borderWidth: 1, borderColor: "#E0E7E1", borderRadius: 18, backgroundColor: "#FFFFFF" },
  completedCard: { borderColor: "#A7D6B4", backgroundColor: "#F5FBF6" },
  badge: { width: 54, height: 54, alignItems: "center", justifyContent: "center", borderRadius: 17, backgroundColor: "#EEF1EE", opacity: 0.58 },
  completedBadge: { backgroundColor: "#DDF2E3", opacity: 1 },
  badgeIcon: { fontSize: 27 },
  challengeContent: { flex: 1, marginLeft: 14 },
  challengeTitleRow: { flexDirection: "row", alignItems: "center", justifyContent: "space-between", gap: 8 },
  challengeTitle: { flex: 1, color: "#26352B", fontSize: 16, fontWeight: "800" },
  status: { color: "#6F7C72", fontSize: 12, fontWeight: "700" },
  completedStatus: { color: "#287A3F" },
  challengeDescription: { marginTop: 5, color: "#6C776E", fontSize: 13, lineHeight: 19 },
  progressTrack: { height: 6, marginTop: 12, overflow: "hidden", borderRadius: 3, backgroundColor: "#E7ECE8" },
  progressFill: { height: "100%", borderRadius: 3, backgroundColor: "#8DB69A" },
  completedProgress: { backgroundColor: "#3C9A5F" },
  centered: { flex: 1, alignItems: "center", justifyContent: "center", padding: 28, backgroundColor: "#F3F6F3" },
  stateTitle: { color: "#26352B", fontSize: 20, fontWeight: "800", textAlign: "center" },
  stateDescription: { marginTop: 10, color: "#6A776D", fontSize: 14, lineHeight: 21, textAlign: "center" },
  retryButton: { marginTop: 20, paddingHorizontal: 22, paddingVertical: 12, borderRadius: 12, backgroundColor: "#287A3F" },
  retryButtonText: { color: "#FFFFFF", fontSize: 14, fontWeight: "800" },
  refreshError: { marginTop: 18, color: "#C23A31", fontSize: 13, textAlign: "center" },
});
