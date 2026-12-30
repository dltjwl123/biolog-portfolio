import { Modal, Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import type { MyIdentificationOpinionResponse } from "@/api/observations";
import { shouldShowScientificName } from "@/domain/speciesName";
import { ObservationAvailabilityBadges } from "@/features/community-identification/ObservationAvailabilityBadges";
import { formatLocalDateTime } from "@/utils/dateTime";

interface IdentificationOpinionDetailModalProps {
  entry: MyIdentificationOpinionResponse | null;
  onClose: () => void;
}

export function IdentificationOpinionDetailModal({
  entry,
  onClose,
}: IdentificationOpinionDetailModalProps): React.JSX.Element {
  const insets = useSafeAreaInsets();

  return (
    <Modal
      animationType="fade"
      onRequestClose={onClose}
      statusBarTranslucent
      transparent
      visible={entry !== null}
    >
      <View
        style={[
          styles.backdrop,
          {
            paddingTop: insets.top + 24,
            paddingBottom: insets.bottom + 24,
          },
        ]}
      >
        <Pressable
          accessibilityLabel="커뮤니티 의견 전체 닫기"
          onPress={onClose}
          style={StyleSheet.absoluteFill}
        />
        <View accessibilityViewIsModal style={styles.dialog}>
          <View style={styles.header}>
            <Text style={styles.title}>커뮤니티 의견 전체</Text>
            <Pressable
              accessibilityLabel="커뮤니티 의견 전체 닫기"
              accessibilityRole="button"
              onPress={onClose}
              style={({ pressed }) => [
                styles.closeButton,
                pressed ? styles.pressed : null,
              ]}
            >
              <Text style={styles.closeButtonText}>×</Text>
            </Pressable>
          </View>

          {entry ? (
            <>
              <View style={styles.summary}>
                <Text style={styles.speciesName}>{entry.opinionSpeciesName}</Text>
                {shouldShowScientificName({
                  speciesName: entry.opinionSpeciesName,
                  scientificName: entry.opinionScientificName,
                }) ? (
                  <Text style={styles.scientificName}>
                    {entry.opinionScientificName}
                  </Text>
                ) : null}
                <View style={styles.observationRow}>
                  <Text style={styles.observationName}>
                    관찰 기록 · {entry.observationSpeciesName}
                  </Text>
                  <ObservationAvailabilityBadges
                    isDeleted={entry.observationDeleted}
                    isInvisible={entry.observationInvisible}
                  />
                </View>
              </View>

              <ScrollView
                contentContainerStyle={styles.descriptionContent}
                style={styles.descriptionScroll}
              >
                <Text selectable style={styles.description}>
                  {entry.description ?? "이 식물이라고 생각한 이유를 작성하지 않았어요."}
                </Text>
              </ScrollView>

              <Text style={styles.timestamp}>
                {formatLocalDateTime(entry.createdAt)}
                {entry.edited
                  ? ` · 수정됨 ${formatLocalDateTime(entry.updatedAt)}`
                  : ""}
              </Text>
            </>
          ) : null}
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
    paddingHorizontal: 24,
    backgroundColor: "rgba(15, 30, 19, 0.48)",
  },
  dialog: {
    width: "100%",
    maxWidth: 520,
    maxHeight: "82%",
    overflow: "hidden",
    borderRadius: 20,
    backgroundColor: "#FFFFFF",
  },
  header: {
    minHeight: 58,
    flexDirection: "row",
    alignItems: "center",
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: "#DCE7DE",
    paddingLeft: 20,
  },
  title: { flex: 1, color: "#18351F", fontSize: 17, fontWeight: "800" },
  closeButton: {
    width: 56,
    height: 56,
    alignItems: "center",
    justifyContent: "center",
  },
  closeButtonText: { color: "#526158", fontSize: 30, lineHeight: 34 },
  summary: { gap: 5, paddingHorizontal: 20, paddingTop: 18 },
  speciesName: { color: "#287A3F", fontSize: 18, fontWeight: "800" },
  scientificName: { color: "#718077", fontSize: 12, fontStyle: "italic" },
  observationRow: { flexDirection: "row", alignItems: "center", gap: 8 },
  observationName: {
    flex: 1,
    color: "#4F7158",
    fontSize: 12,
    fontWeight: "700",
  },
  descriptionScroll: { flexShrink: 1, marginTop: 18 },
  descriptionContent: { paddingHorizontal: 20, paddingBottom: 8 },
  description: { color: "#2E4033", fontSize: 15, lineHeight: 24 },
  timestamp: {
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopColor: "#E7EDE8",
    paddingHorizontal: 20,
    paddingVertical: 14,
    color: "#849087",
    fontSize: 11,
  },
  pressed: { opacity: 0.6 },
});
