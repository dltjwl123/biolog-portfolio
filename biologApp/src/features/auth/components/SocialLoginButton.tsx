import { Image, type ImageSource } from "expo-image";
import { Platform, Pressable, StyleSheet, Text, View } from "react-native";

export type SocialProvider = "google" | "apple" | "kakao" | "naver";

interface SocialLoginButtonProps {
  provider: SocialProvider;
  onPress: () => void | Promise<void>;
  disabled?: boolean;
}

interface ProviderAppearance {
  title: string;
  backgroundColor: string;
  borderColor: string;
  textColor: string;
  icon: ImageSource;
  iconGap: number;
}

const providers: Record<SocialProvider, ProviderAppearance> = {
  apple: {
    title: "Apple",
    backgroundColor: "#000000",
    borderColor: "#000000",
    textColor: "#FFFFFF",
    icon: require("../../../../assets/images/auth/apple.svg"),
    // Apple's artwork already includes horizontal padding around the logo.
    iconGap: 2,
  },
  google: {
    title: "Google",
    backgroundColor: "#FFFFFF",
    borderColor: "#747775",
    textColor: "#1F1F1F",
    icon: require("../../../../assets/images/auth/google.png"),
    iconGap: Platform.OS === "ios" ? 12 : 10,
  },
  kakao: {
    title: "카카오",
    backgroundColor: "#FEE500",
    borderColor: "#FEE500",
    textColor: "rgba(0, 0, 0, 0.85)",
    icon: require("../../../../assets/images/auth/kakao.svg"),
    iconGap: 10,
  },
  naver: {
    title: "네이버",
    backgroundColor: "#03A94D",
    borderColor: "#03A94D",
    textColor: "#FFFFFF",
    icon: require("../../../../assets/images/auth/naver.png"),
    iconGap: 8,
  },
} as const;

export function SocialLoginButton({
  provider,
  onPress,
  disabled = false,
}: SocialLoginButtonProps): React.JSX.Element {
  const config: ProviderAppearance = providers[provider];

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${config.title}로 계속하기`}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [
        styles.button,
        {
          backgroundColor: config.backgroundColor,
          borderColor: config.borderColor,
        },
        disabled ? styles.disabled : null,
        pressed && !disabled ? styles.pressed : null,
      ]}
    >
      <View style={styles.content}>
        <Image
          accessible={false}
          source={config.icon}
          contentFit="contain"
          style={[
            styles.icon,
            provider === "apple" ? styles.appleIcon : null,
            { marginRight: config.iconGap },
          ]}
        />
        <Text style={[styles.text, { color: config.textColor }]}>
          {config.title}로 계속하기
        </Text>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: {
    height: 56,
    marginBottom: 12,
    borderWidth: 1,
    borderRadius: 12,
    justifyContent: "center",
  },
  content: { flexDirection: "row", alignItems: "center", justifyContent: "center" },
  icon: { width: 20, height: 20 },
  // Preserve the official 24:44 artwork and its padding at the button height.
  appleIcon: { width: (24 / 44) * 56, height: 56 },
  text: { fontSize: 16, fontWeight: "600" },
  disabled: { opacity: 0.5 },
  pressed: { opacity: 0.8 },
});
