import { StyleSheet, Text, View } from "react-native";

import { AppleLoginButton } from "@/features/auth/components/AppleLoginButton";
import { SocialLoginButton } from "@/features/auth/components/SocialLoginButton";

interface SocialAuthOptionsProps {
  disabled?: boolean;
  appleError?: string;
  isAppleLoading: boolean;
  onApplePress: () => void | Promise<void>;
  googleError?: string;
  isGoogleLoading: boolean;
  isKakaoLoading: boolean;
  isNaverLoading: boolean;
  kakaoError?: string;
  naverError?: string;
  onGooglePress: () => void | Promise<void>;
  onKakaoPress: () => void | Promise<void>;
  onNaverPress: () => void | Promise<void>;
  mode: "login" | "signup";
}

export function SocialAuthOptions({
  disabled = false,
  appleError,
  isAppleLoading,
  onApplePress,
  googleError,
  isGoogleLoading,
  isKakaoLoading,
  isNaverLoading,
  kakaoError,
  naverError,
  onGooglePress,
  onKakaoPress,
  onNaverPress,
}: SocialAuthOptionsProps): React.JSX.Element {
  const optionsDisabled: boolean =
    disabled || isAppleLoading || isGoogleLoading || isKakaoLoading || isNaverLoading;

  return (
    <View>
      <SocialLoginButton
        disabled={optionsDisabled}
        onPress={onGooglePress}
        provider="google"
      />
      {isGoogleLoading ? (
        <Text style={styles.status}>Google 로그인 중...</Text>
      ) : null}
      {googleError ? <Text style={styles.error}>{googleError}</Text> : null}
      <AppleLoginButton disabled={optionsDisabled} onPress={onApplePress} />
      {isAppleLoading ? <Text style={styles.status}>Apple 로그인 중...</Text> : null}
      {appleError ? <Text style={styles.error}>{appleError}</Text> : null}
      <SocialLoginButton
        disabled={optionsDisabled}
        onPress={onKakaoPress}
        provider="kakao"
      />
      {isKakaoLoading ? (
        <Text style={styles.status}>카카오 로그인 중...</Text>
      ) : null}
      {kakaoError ? <Text style={styles.error}>{kakaoError}</Text> : null}
      <SocialLoginButton
        disabled={optionsDisabled}
        onPress={onNaverPress}
        provider="naver"
      />
      {isNaverLoading ? (
        <Text style={styles.status}>네이버 로그인 중...</Text>
      ) : null}
      {naverError ? <Text style={styles.error}>{naverError}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  status: {
    marginTop: -4,
    marginBottom: 12,
    color: "#666666",
    textAlign: "center",
    fontSize: 13,
  },
  error: {
    marginBottom: 12,
    color: "#D92D20",
    textAlign: "center",
    fontSize: 13,
  },
});
