import { StyleSheet, Text, View } from "react-native";

interface ObservationAvailabilityBadgesProps {
  isDeleted: boolean;
  isInvisible: boolean;
}

export function ObservationAvailabilityBadges({
  isDeleted,
  isInvisible,
}: ObservationAvailabilityBadgesProps): React.JSX.Element | null {
  if (!isDeleted && !isInvisible) {
    return null;
  }

  return (
    <View style={styles.container}>
      {isInvisible ? (
        <View style={[styles.badge, styles.invisibleBadge]}>
          <Text style={[styles.badgeText, styles.invisibleBadgeText]}>관찰 비공개</Text>
        </View>
      ) : null}
      {isDeleted ? (
        <View style={[styles.badge, styles.deletedBadge]}>
          <Text style={[styles.badgeText, styles.deletedBadgeText]}>관찰 삭제됨</Text>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flexDirection: "row", flexWrap: "wrap", gap: 4 },
  badge: { borderRadius: 9, paddingHorizontal: 7, paddingVertical: 3 },
  badgeText: { fontSize: 10, fontWeight: "800" },
  invisibleBadge: { backgroundColor: "#E6E9E7" },
  invisibleBadgeText: { color: "#505852" },
  deletedBadge: { backgroundColor: "#FEE4E2" },
  deletedBadgeText: { color: "#B42318" },
});
