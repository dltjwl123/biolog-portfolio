import { SymbolView } from "expo-symbols";
import {
  Image,
  type ImageSourcePropType,
  StyleSheet,
  View,
} from "react-native";

import { getApiUrl } from "@/api/client";

interface ProfileThumbnailProps {
  nickname: string;
  size?: number;
  thumbnailUrl: string | null;
}

export function ProfileThumbnail({
  nickname,
  size = 24,
  thumbnailUrl,
}: ProfileThumbnailProps): React.JSX.Element {
  const imageSource: ImageSourcePropType | undefined = thumbnailUrl
    ? { uri: getApiUrl(thumbnailUrl) }
    : undefined;

  return (
    <View
      accessibilityLabel={`${nickname} 프로필 사진`}
      accessibilityRole="image"
      style={[
        styles.container,
        { width: size, height: size, borderRadius: size / 2 },
      ]}
    >
      {imageSource ? (
        <Image
          resizeMode="cover"
          source={imageSource}
          style={styles.image}
        />
      ) : (
        <SymbolView
          name={{
            ios: "person.crop.circle.fill",
            android: "account_circle",
            web: "account_circle",
          }}
          size={size}
          tintColor="#AAB8AD"
        />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    overflow: "hidden",
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#EFF4EF",
  },
  image: { width: "100%", height: "100%" },
});
