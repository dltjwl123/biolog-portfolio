import { Image } from "expo-image";
import { useState, type ReactElement } from "react";
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from "react-native";

interface ComparisonPhotoProps {
  uri: string | undefined;
  label: string;
  compact?: boolean;
  onPress?: () => void;
}

// URI가 바뀌면 key로 다시 마운트하여 이전 사진의 실패 상태를 남기지 않습니다.
export function ComparisonPhoto({ uri, label, compact = false, onPress }: ComparisonPhotoProps): ReactElement {
  const [failed, setFailed] = useState<boolean>(false);
  const [loading, setLoading] = useState<boolean>(true);
  const [attempt, setAttempt] = useState<number>(0);

  if (!uri || failed) {
    return (
      <View style={styles.placeholder}>
        <Text style={styles.message}>{compact ? "사진 없음" : uri ? "사진을 불러오지 못했어요" : "비교 사진이 없어요"}</Text>
        {uri && !compact ? (
          <Pressable
            accessibilityRole="button"
            onPress={() => { setFailed(false); setLoading(true); setAttempt(attempt + 1); }}
            style={styles.retry}
          >
            <Text style={styles.retryText}>다시 불러오기</Text>
          </Pressable>
        ) : null}
      </View>
    );
  }

  return (
    <Pressable accessibilityRole={onPress ? "button" : undefined} accessibilityLabel={onPress ? `${label} 확대` : undefined} disabled={!onPress} onPress={onPress} style={styles.container}>
      <Image
        key={`${uri}-${attempt}`}
        source={{ uri }}
        accessibilityLabel={label}
        contentFit="contain"
        cachePolicy="memory-disk"
        style={StyleSheet.absoluteFill}
        onLoad={() => setLoading(false)}
        onError={() => { setFailed(true); setLoading(false); }}
      />
      {loading ? <ActivityIndicator style={styles.loading} color="#52705C" size="small" /> : null}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, width: "100%", backgroundColor: "#EDF1EC" },
  placeholder: { flex: 1, width: "100%", alignItems: "center", justifyContent: "center", gap: 8, backgroundColor: "#EDF1EC" },
  message: { color: "#657368", fontSize: 12, textAlign: "center", paddingHorizontal: 6 },
  loading: { position: "absolute", top: 0, bottom: 0, left: 0, right: 0 },
  retry: { minHeight: 44, justifyContent: "center", paddingHorizontal: 16 },
  retryText: { color: "#287A3F", fontWeight: "700" },
});
