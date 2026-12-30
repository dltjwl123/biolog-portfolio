import { router } from "expo-router";
import {
  type GestureResponderEvent,
  Pressable,
  StyleSheet,
  Text,
} from "react-native";

import { ProfileThumbnail } from "@/features/profile/components/ProfileThumbnail";

interface ProfileIdentityProps {
  label?: string;
  nickname: string;
  thumbnailUrl: string | null;
  userId: number;
}

export function ProfileIdentity({
  label,
  nickname,
  thumbnailUrl,
  userId,
}: ProfileIdentityProps): React.JSX.Element {
  const displayName: string = label ? `${label} ${nickname}` : nickname;
  const handlePress = (event: GestureResponderEvent): void => {
    event.stopPropagation();
    router.push({
      pathname: "/users/[userId]",
      params: { userId: String(userId) },
    });
  };

  return (
    <Pressable
      accessibilityLabel={`${nickname} 프로필 보기`}
      accessibilityRole="button"
      onPress={handlePress}
      style={({ pressed }) => [
        styles.container,
        pressed ? styles.pressed : null,
      ]}
    >
      <ProfileThumbnail
        nickname={nickname}
        size={24}
        thumbnailUrl={thumbnailUrl}
      />
      <Text numberOfLines={1} style={styles.nickname}>
        {displayName}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  container: {
    flexShrink: 1,
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
  },
  nickname: { flexShrink: 1, color: "#4F7158", fontSize: 12, fontWeight: "800" },
  pressed: { opacity: 0.6 },
});
