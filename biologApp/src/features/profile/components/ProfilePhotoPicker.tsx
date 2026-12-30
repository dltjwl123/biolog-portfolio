import { SymbolView } from "expo-symbols";
import {
  Image,
  type ImageSourcePropType,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";

interface ProfilePhotoPickerProps {
  editable?: boolean;
  error?: string;
  onRemove?: () => void;
  onPress?: () => void | Promise<void>;
  size?: number;
  source?: ImageSourcePropType;
}

export function ProfilePhotoPicker({
  editable = false,
  error,
  onRemove,
  onPress,
  size = 116,
  source,
}: ProfilePhotoPickerProps): React.JSX.Element {
  return (
    <View style={styles.container}>
      <Pressable
        accessibilityLabel={editable ? "프로필 사진 선택" : "프로필 사진"}
        accessibilityRole={editable ? "button" : "image"}
        disabled={!editable}
        onPress={onPress}
        style={({ pressed }) => [
          styles.photoButton,
          { width: size, height: size, borderRadius: size / 2 },
          pressed ? styles.pressed : null,
        ]}
      >
        {source ? (
          <Image
            resizeMode="cover"
            source={source}
            style={[styles.photo, { borderRadius: size / 2 }]}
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
        {editable ? (
          <View style={styles.editBadge}>
            <SymbolView
              name={{ ios: "camera.fill", android: "photo_camera", web: "photo_camera" }}
              size={17}
              tintColor="#FFFFFF"
            />
          </View>
        ) : null}
      </Pressable>
      {editable ? (
        <View style={styles.actions}>
          <Text style={styles.guide}>사진 선택</Text>
          {source && onRemove ? (
            <Pressable
              accessibilityRole="button"
              onPress={onRemove}
              style={({ pressed }) => [
                styles.removeButton,
                pressed ? styles.pressed : null,
              ]}
            >
              <Text style={styles.removeText}>사진 삭제</Text>
            </Pressable>
          ) : null}
        </View>
      ) : null}
      {error ? <Text style={styles.error}>{error}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { alignItems: "center" },
  photoButton: {
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#EFF4EF",
  },
  photo: { width: "100%", height: "100%" },
  editBadge: {
    position: "absolute",
    right: 2,
    bottom: 2,
    width: 34,
    height: 34,
    borderRadius: 17,
    borderWidth: 2,
    borderColor: "#FFFFFF",
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#3C9A5F",
  },
  pressed: { opacity: 0.7 },
  actions: {
    alignItems: "center",
    gap: 10,
    marginTop: 8,
  },
  guide: { color: "#3C9A5F", fontSize: 14, fontWeight: "600" },
  removeButton: {
    minWidth: 104,
    minHeight: 40,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: 18,
    borderWidth: 1,
    borderColor: "#D92D20",
    borderRadius: 10,
    backgroundColor: "#FFFFFF",
  },
  removeText: { color: "#D92D20", fontSize: 14, fontWeight: "600" },
  error: { marginTop: 6, color: "#D92D20", fontSize: 13, textAlign: "center" },
});
