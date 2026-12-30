import { useLocalSearchParams } from "expo-router";
import { Pressable, StyleSheet, Text, View } from "react-native";

import { AuthDivider } from "@/features/auth/components/AuthDivider";
import { AuthHeader } from "@/features/auth/components/AuthHeader";
import { AuthKeyboardScreen } from "@/features/auth/components/AuthKeyboardScreen";
import { PrimaryButton } from "@/features/auth/components/PrimaryButton";
import { SocialAuthOptions } from "@/features/auth/components/SocialAuthOptions";
import { useAuthOperationLock } from "@/features/auth/hooks/useAuthOperationLock";
import { useGoogleAuthFlow } from "@/features/auth/hooks/useGoogleAuthFlow";
import { useKakaoAuthFlow } from "@/features/auth/hooks/useKakaoAuthFlow";
import { useAppleAuthFlow } from "@/features/auth/hooks/useAppleAuthFlow";
import { useNaverAuthFlow } from "@/features/auth/hooks/useNaverAuthFlow";
import {
  continueEmailSignup,
  normalizeAuthenticationReturnTo,
  switchToLogin,
} from "@/features/auth/navigation";

export default function SignUpScreen() {
  const parameters = useLocalSearchParams<{ returnTo?: string | string[] }>();
  const returnTo = normalizeAuthenticationReturnTo(parameters.returnTo);
  const acquireAuthentication = useAuthOperationLock();
  const googleAuth = useGoogleAuthFlow("signup", acquireAuthentication, returnTo);
  const kakaoAuth = useKakaoAuthFlow("signup", acquireAuthentication, returnTo);
  const appleAuth = useAppleAuthFlow("signup", acquireAuthentication, returnTo);
  const naverAuth = useNaverAuthFlow("signup", acquireAuthentication, returnTo);
  const screenIsBusy =
    googleAuth.isLoading || kakaoAuth.isLoading || naverAuth.isLoading || appleAuth.isLoading;

  return (
    <AuthKeyboardScreen>
      <AuthHeader subtitle="회원가입 방법을 선택해주세요." title="회원가입" />
      <View style={styles.emailButton}>
        <PrimaryButton
          disabled={screenIsBusy}
          onPress={() => continueEmailSignup(returnTo)}
          title="이메일로 회원가입"
        />
      </View>
      <AuthDivider />
      <SocialAuthOptions
        googleError={googleAuth.error}
        isGoogleLoading={googleAuth.isLoading}
        isKakaoLoading={kakaoAuth.isLoading}
        appleError={appleAuth.error}
        isAppleLoading={appleAuth.isLoading}
        onApplePress={appleAuth.start}
        isNaverLoading={naverAuth.isLoading}
        kakaoError={kakaoAuth.error}
        mode="signup"
        naverError={naverAuth.error}
        onGooglePress={googleAuth.start}
        onKakaoPress={kakaoAuth.start}
        onNaverPress={naverAuth.start}
      />
      <Pressable
        disabled={screenIsBusy}
        onPress={() => switchToLogin(returnTo)}
      >
        <Text style={[styles.link, screenIsBusy ? styles.disabled : null]}>
          이미 계정이 있으신가요? 로그인
        </Text>
      </Pressable>
    </AuthKeyboardScreen>
  );
}

const styles = StyleSheet.create({
  emailButton: { marginTop: 36 },
  link: {
    marginTop: 24,
    color: "#4CAF50",
    textAlign: "center",
    fontSize: 15,
    fontWeight: "600",
  },
  disabled: { opacity: 0.5 },
});
