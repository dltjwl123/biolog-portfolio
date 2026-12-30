import {
  type GestureResponderEvent,
  Image,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";

import type {
  MyIdentificationOpinionResponse,
  ObservationCollectionEntryResponse,
} from "@/api/observations";
import { shouldShowScientificName } from "@/domain/speciesName";
import { ObservationAvailabilityBadges } from "@/features/community-identification/ObservationAvailabilityBadges";
import { formatLocalDate, formatLocalDateTime } from "@/utils/dateTime";

interface CollectionActivityItemProps {
  entry: ObservationCollectionEntryResponse;
  onPress: () => void;
}

export function CollectionActivityItem({
  entry,
  onPress,
}: CollectionActivityItemProps): React.JSX.Element {
  const hasInvisibleObservations: boolean = entry.invisibleObservationCount > 0;

  return (
    <Pressable
      accessibilityLabel={`${entry.speciesName} 도감 상세 보기${
        hasInvisibleObservations
          ? `, 비공개 관찰 ${entry.invisibleObservationCount}회 포함`
          : ""
      }`}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.collectionItem,
        pressed ? styles.pressed : null,
      ]}
    >
      {entry.representativeImageUrl ? (
        <Image
          accessibilityLabel={`${entry.speciesName} 대표 사진`}
          source={{ uri: entry.representativeImageUrl }}
          style={styles.thumbnail}
        />
      ) : (
        <View style={[styles.thumbnail, styles.imagePlaceholder]}>
          <Text style={styles.placeholderIcon}>🌿</Text>
        </View>
      )}
      <View style={styles.itemContent}>
        <View style={styles.nameRow}>
          <Text numberOfLines={1} style={styles.itemName}>
            {entry.speciesName}
          </Text>
          <Text style={styles.count}>{entry.observationCount}회</Text>
        </View>
        {shouldShowScientificName(entry) ? (
          <Text numberOfLines={1} style={styles.scientificName}>
            {entry.scientificName}
          </Text>
        ) : null}
        <Text style={styles.timestamp}>
          최근 관찰 {formatLocalDate(entry.lastObservedAt)}
        </Text>
        {hasInvisibleObservations ? (
          <View style={styles.invisibleBadge}>
            <Text style={styles.invisibleBadgeText}>
              비공개 관찰 {entry.invisibleObservationCount}회 포함
            </Text>
          </View>
        ) : null}
      </View>
      <Text style={styles.arrow}>›</Text>
    </Pressable>
  );
}

interface IdentificationOpinionActivityItemProps {
  entry: MyIdentificationOpinionResponse;
  onPress: () => void;
  onShowFullOpinion?: () => void;
  onReport?: () => void;
}

export function IdentificationOpinionActivityItem({
  entry,
  onPress,
  onShowFullOpinion,
  onReport,
}: IdentificationOpinionActivityItemProps): React.JSX.Element {
  const handleShowFullOpinion = (event: GestureResponderEvent): void => {
    event.stopPropagation();
    onShowFullOpinion?.();
  };
  const handleReport = (event: GestureResponderEvent): void => {
    event.stopPropagation();
    onReport?.();
  };

  return (
    <Pressable
      accessibilityLabel={`${entry.opinionSpeciesName} 커뮤니티 의견의 관찰 기록 보기`}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.opinionItem,
        pressed ? styles.pressed : null,
      ]}
    >
      {entry.observationImageUrl ? (
        <Image
          accessibilityLabel={`${entry.observationSpeciesName} 관찰 사진`}
          source={{ uri: entry.observationImageUrl }}
          style={styles.thumbnail}
        />
      ) : (
        <View style={[styles.thumbnail, styles.imagePlaceholder]}>
          <Text style={styles.placeholderIcon}>🌿</Text>
        </View>
      )}
      <View style={styles.itemContent}>
        {onReport ? (
          <Pressable
            accessibilityLabel="커뮤니티 의견 신고"
            accessibilityRole="button"
            onPress={handleReport}
            style={styles.reportButton}
          >
            <Text style={styles.reportButtonText}>신고</Text>
          </Pressable>
        ) : null}
        <Text numberOfLines={1} style={styles.itemName}>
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
        <View style={styles.observationStatusRow}>
          <Text numberOfLines={1} style={styles.observationName}>
            관찰 기록 · {entry.observationSpeciesName}
          </Text>
          <ObservationAvailabilityBadges
            isDeleted={entry.observationDeleted}
            isInvisible={entry.observationInvisible}
          />
        </View>
        {entry.description ? (
          <Text numberOfLines={2} style={styles.description}>
            {entry.description}
          </Text>
        ) : null}
        {entry.description && onShowFullOpinion ? (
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
        <Text style={styles.timestamp}>{formatLocalDateTime(entry.createdAt)}</Text>
      </View>
      <Text style={styles.arrow}>›</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  collectionItem: {
    flexDirection: "row",
    alignItems: "center",
    gap: 12,
    paddingVertical: 10,
  },
  opinionItem: {
    flexDirection: "row",
    alignItems: "center",
    gap: 10,
    paddingVertical: 12,
  },
  thumbnail: { width: 58, height: 58, borderRadius: 10 },
  imagePlaceholder: { alignItems: "center", justifyContent: "center", backgroundColor: "#E8EFE9" },
  placeholderIcon: { fontSize: 24 },
  itemContent: { flex: 1, gap: 2 },
  nameRow: { flexDirection: "row", alignItems: "center", gap: 8 },
  itemName: { flex: 1, color: "#23442B", fontSize: 14, fontWeight: "800" },
  count: { color: "#287A3F", fontSize: 12, fontWeight: "800" },
  scientificName: { color: "#718077", fontSize: 11, fontStyle: "italic" },
  observationStatusRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
  },
  observationName: {
    flex: 1,
    color: "#4F7158",
    fontSize: 11,
    fontWeight: "700",
  },
  description: { marginTop: 3, color: "#394B3D", fontSize: 12, lineHeight: 18 },
  fullOpinionButton: { alignSelf: "flex-start", paddingVertical: 2 },
  fullOpinionButtonText: { color: "#287A3F", fontSize: 11, fontWeight: "800" },
  reportButton: { position: "absolute", top: 0, right: 0, zIndex: 1, paddingHorizontal: 6, paddingVertical: 4 },
  reportButtonText: { color: "#A53A32", fontSize: 10, fontWeight: "800" },
  timestamp: { color: "#849087", fontSize: 10 },
  invisibleBadge: {
    alignSelf: "flex-start",
    marginTop: 3,
    borderRadius: 10,
    paddingHorizontal: 8,
    paddingVertical: 4,
    backgroundColor: "#C9CECA",
  },
  invisibleBadgeText: { color: "#505852", fontSize: 10, fontWeight: "800" },
  arrow: { color: "#6D7D71", fontSize: 24 },
  pressed: { opacity: 0.6 },
});
