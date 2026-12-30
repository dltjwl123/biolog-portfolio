import { Modal, Pressable, ScrollView, StyleSheet, Text, View } from "react-native";

import type { UnlockedChallengeResponse } from "@/api/challenges";

interface ChallengeUnlockModalProps {
  challenges: UnlockedChallengeResponse[];
  onContinue: () => void;
  onViewChallenges: () => void;
}

export function ChallengeUnlockModal({
  challenges,
  onContinue,
  onViewChallenges,
}: ChallengeUnlockModalProps): React.JSX.Element {
  return (
    <Modal
      animationType="fade"
      onRequestClose={onContinue}
      statusBarTranslucent
      transparent
      visible={challenges.length > 0}
    >
      <View style={styles.backdrop}>
        <View accessibilityRole="alert" style={styles.card}>
          <Text style={styles.celebration}>🎉</Text>
          <Text style={styles.title}>새 배지를 받았어요!</Text>
          <Text style={styles.description}>
            탐험을 이어가며 다음 배지에도 도전해보세요.
          </Text>
          <ScrollView
            contentContainerStyle={styles.badges}
            style={styles.badgeScroll}
          >
            {challenges.map((challenge: UnlockedChallengeResponse) => (
              <View key={challenge.code} style={styles.badgeRow}>
                <View style={styles.badgeIconBox}>
                  <Text style={styles.badgeIcon}>{challenge.badgeIcon}</Text>
                </View>
                <View style={styles.badgeCopy}>
                  <Text style={styles.badgeLabel}>배지 획득</Text>
                  <Text style={styles.badgeTitle}>{challenge.title}</Text>
                </View>
              </View>
            ))}
          </ScrollView>
          <Pressable
            accessibilityRole="button"
            onPress={onViewChallenges}
            style={styles.primaryButton}
          >
            <Text style={styles.primaryButtonText}>도전과제 보기</Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            onPress={onContinue}
            style={styles.secondaryButton}
          >
            <Text style={styles.secondaryButtonText}>계속 탐험하기</Text>
          </Pressable>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    padding: 24,
    backgroundColor: "rgba(11, 30, 17, 0.62)",
  },
  card: {
    width: "100%",
    maxWidth: 420,
    alignItems: "center",
    padding: 24,
    borderRadius: 24,
    backgroundColor: "#FFFFFF",
  },
  celebration: { fontSize: 42 },
  title: { marginTop: 8, color: "#183D24", fontSize: 23, fontWeight: "800" },
  description: {
    marginTop: 8,
    color: "#667268",
    fontSize: 14,
    lineHeight: 20,
    textAlign: "center",
  },
  badgeScroll: { width: "100%", maxHeight: 216, marginTop: 20 },
  badges: { gap: 10 },
  badgeRow: {
    width: "100%",
    flexDirection: "row",
    alignItems: "center",
    padding: 14,
    borderWidth: 1,
    borderColor: "#CDE5D4",
    borderRadius: 16,
    backgroundColor: "#F2FAF4",
  },
  badgeIconBox: {
    width: 52,
    height: 52,
    alignItems: "center",
    justifyContent: "center",
    borderRadius: 16,
    backgroundColor: "#DDF2E3",
  },
  badgeIcon: { fontSize: 28 },
  badgeCopy: { flex: 1, marginLeft: 14 },
  badgeLabel: { color: "#3C9A5F", fontSize: 12, fontWeight: "700" },
  badgeTitle: { marginTop: 3, color: "#203126", fontSize: 17, fontWeight: "800" },
  primaryButton: {
    width: "100%",
    alignItems: "center",
    marginTop: 22,
    paddingVertical: 14,
    borderRadius: 14,
    backgroundColor: "#287A3F",
  },
  primaryButtonText: { color: "#FFFFFF", fontSize: 15, fontWeight: "800" },
  secondaryButton: { paddingHorizontal: 20, paddingVertical: 13 },
  secondaryButtonText: { color: "#526258", fontSize: 14, fontWeight: "700" },
});
