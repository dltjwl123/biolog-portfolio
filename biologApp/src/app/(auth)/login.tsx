import { useLocalSearchParams, useRouter } from "expo-router";
import { useEffect, useState } from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";

import { login } from "@/api/auth";
import { getApiErrorMessage } from "@/api/client";
import { AuthDivider } from "@/features/auth/components/AuthDivider";
import { AuthHeader } from "@/features/auth/components/AuthHeader";
import { AuthKeyboardScreen } from "@/features/auth/components/AuthKeyboardScreen";
import { FormInput } from "@/features/auth/components/FormInput";
import { PrimaryButton } from "@/features/auth/components/PrimaryButton";
import { SocialAuthOptions } from "@/features/auth/components/SocialAuthOptions";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { useAuthOperationLock } from "@/features/auth/hooks/useAuthOperationLock";
import { useGoogleAuthFlow } from "@/features/auth/hooks/useGoogleAuthFlow";
import { useKakaoAuthFlow } from "@/features/auth/hooks/useKakaoAuthFlow";
import { useAppleAuthFlow } from "@/features/auth/hooks/useAppleAuthFlow";
import { useNaverAuthFlow } from "@/features/auth/hooks/useNaverAuthFlow";
import {
  deleteRememberedEmail,
  loadRememberedEmail,
  saveRememberedEmail,
} from "@/features/auth/services/rememberedEmail";
import {
  completeAuthentication,
  normalizeAuthenticationReturnTo,
  switchToSignup,
} from "@/features/auth/navigation";
import {
  EMAIL_MAX_LENGTH,
  PASSWORD_MAX_LENGTH,
  isValidEmail,
  normalizeEmail,
} from "@/features/auth/validation";

export default function LoginScreen() {
  const parameters = useLocalSearchParams<{ returnTo?: string | string[] }>();
  const router = useRouter();
  const returnTo = normalizeAuthenticationReturnTo(parameters.returnTo);
  const { establishSession } = useAuth();
  const acquireAuthentication = useAuthOperationLock();
  const googleAuth = useGoogleAuthFlow("login", acquireAuthentication, returnTo);
  const kakaoAuth = useKakaoAuthFlow("login", acquireAuthentication, returnTo);
  const appleAuth = useAppleAuthFlow("login", acquireAuthentication, returnTo);
  const naverAuth = useNaverAuthFlow("login", acquireAuthentication, returnTo);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [rememberEmail, setRememberEmail] = useState(false);
  const [error, setError] = useState("");
  const [isLoggingIn, setIsLoggingIn] = useState(false);
  const screenIsBusy =
    isLoggingIn ||
    googleAuth.isLoading ||
    kakaoAuth.isLoading ||
    naverAuth.isLoading || appleAuth.isLoading;

  useEffect((): (() => void) => {
    let active = true;
    void loadRememberedEmail().then((storedEmail: string | null): void => {
      if (!active || !storedEmail) {
        return;
      }
      setEmail((currentEmail: string): string => currentEmail || storedEmail);
      setRememberEmail(true);
    });

    return (): void => {
      active = false;
    };
  }, []);

  const handleLogin = async (): Promise<void> => {
    if (!isValidEmail(email)) {
      setError("올바른 이메일 주소를 입력해주세요.");
      return;
    }
    if (!password) {
      setError("비밀번호를 입력해주세요.");
      return;
    }

    const releaseAuthentication = acquireAuthentication();
    if (!releaseAuthentication) {
      return;
    }

    setIsLoggingIn(true);
    setError("");
    try {
      const normalizedEmail: string = normalizeEmail(email);
      const result = await login(normalizedEmail, password);
      try {
        if (rememberEmail) {
          await saveRememberedEmail(normalizedEmail);
        } else {
          await deleteRememberedEmail();
        }
      } catch {
        console.error("이메일 저장 설정을 반영하지 못했습니다.");
      }
      await establishSession(result);
      completeAuthentication(returnTo);
    } catch (loginError: unknown) {
      setError(
        getApiErrorMessage(
          loginError,
          "로그인에 실패했습니다. 이메일과 비밀번호를 확인해주세요.",
          {
            401: "이메일 또는 비밀번호가 올바르지 않거나 등록되지 않은 계정입니다.",
          },
        ),
      );
    } finally {
      releaseAuthentication();
      setIsLoggingIn(false);
    }
  };

  return (
    <AuthKeyboardScreen>
      <AuthHeader
        subtitle="이메일 또는 소셜 계정으로 로그인하세요."
        title="로그인"
      />
      <View style={styles.form}>
        <FormInput
          autoCapitalize="none"
          autoCorrect={false}
          keyboardType="email-address"
          label="이메일"
          maxLength={EMAIL_MAX_LENGTH}
          onChangeText={(value) => {
            setEmail(value);
            setError("");
          }}
          placeholder="user@example.org"
          value={email}
        />
        <FormInput
          label="비밀번호"
          maxLength={PASSWORD_MAX_LENGTH}
          onChangeText={(value) => {
            setPassword(value);
            setError("");
          }}
          onSubmitEditing={handleLogin}
          placeholder="비밀번호"
          returnKeyType="done"
          secureTextEntry
          value={password}
        />
        <View style={styles.loginOptions}>
          <Pressable
            accessibilityRole="checkbox"
            accessibilityState={{ checked: rememberEmail, disabled: screenIsBusy }}
            disabled={screenIsBusy}
            onPress={() => {
              if (rememberEmail) {
                void deleteRememberedEmail().catch((): void => {
                  console.error("저장된 이메일을 삭제하지 못했습니다.");
                });
              }
              setRememberEmail(!rememberEmail);
              setError("");
            }}
            style={({ pressed }) => [
              styles.rememberEmail,
              screenIsBusy ? styles.disabled : null,
              pressed && !screenIsBusy ? styles.rememberEmailPressed : null,
            ]}
          >
            <View
              style={[
                styles.checkbox,
                rememberEmail ? styles.checkboxChecked : null,
              ]}
            >
              {rememberEmail ? (
                <View pointerEvents="none" style={styles.checkmark} />
              ) : null}
            </View>
            <Text style={styles.rememberEmailLabel}>아이디 저장</Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            disabled={screenIsBusy}
            onPress={() =>
              router.push(
                isValidEmail(email)
                  ? {
                      pathname: "/forgot-password",
                      params: { email: normalizeEmail(email) },
                    }
                  : "/forgot-password",
              )
            }
          >
            <Text style={[styles.forgotPassword, screenIsBusy ? styles.disabled : null]}>
              비밀번호 찾기
            </Text>
          </Pressable>
        </View>
        {error ? <Text style={styles.error}>{error}</Text> : null}
      </View>
      <PrimaryButton
        disabled={screenIsBusy}
        onPress={handleLogin}
        title={isLoggingIn ? "로그인 중..." : "로그인"}
      />
      <AuthDivider />
      <SocialAuthOptions
        disabled={isLoggingIn}
        googleError={googleAuth.error}
        isGoogleLoading={googleAuth.isLoading}
        isKakaoLoading={kakaoAuth.isLoading}
        appleError={appleAuth.error}
        isAppleLoading={appleAuth.isLoading}
        onApplePress={appleAuth.start}
        isNaverLoading={naverAuth.isLoading}
        kakaoError={kakaoAuth.error}
        mode="login"
        naverError={naverAuth.error}
        onGooglePress={googleAuth.start}
        onKakaoPress={kakaoAuth.start}
        onNaverPress={naverAuth.start}
      />
      <Pressable
        disabled={screenIsBusy}
        onPress={() => switchToSignup(returnTo)}
      >
        <Text style={[styles.link, screenIsBusy ? styles.disabled : null]}>
          계정이 없으신가요? 회원가입
        </Text>
      </Pressable>
    </AuthKeyboardScreen>
  );
}

const styles = StyleSheet.create({
  form: { marginTop: 36, marginBottom: 24 },
  error: { marginTop: 12, color: "#D92D20", fontSize: 13 },
  rememberEmail: {
    flexDirection: "row",
    alignItems: "center",
  },
  loginOptions: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    marginTop: -8,
  },
  rememberEmailPressed: { opacity: 0.7 },
  checkbox: {
    width: 22,
    height: 22,
    alignItems: "center",
    justifyContent: "center",
    borderWidth: 1,
    borderColor: "#AAB3AB",
    borderRadius: 4,
    backgroundColor: "#FFFFFF",
  },
  checkboxChecked: { borderColor: "#4CAF50", backgroundColor: "#4CAF50" },
  checkmark: {
    width: 7,
    height: 12,
    borderRightWidth: 3,
    borderBottomWidth: 3,
    borderColor: "#FFFFFF",
    transform: [{ rotate: "45deg" }, { translateY: -1 }],
  },
  rememberEmailLabel: { marginLeft: 8, color: "#435046", fontSize: 14 },
  forgotPassword: { color: "#3C9A5F", fontSize: 14, fontWeight: "600" },
  link: {
    marginTop: 24,
    color: "#4CAF50",
    textAlign: "center",
    fontSize: 15,
    fontWeight: "600",
  },
  disabled: { opacity: 0.5 },
});
