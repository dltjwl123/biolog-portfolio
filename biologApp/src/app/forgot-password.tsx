import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Alert, Pressable, StyleSheet, Text, View } from "react-native";

import {
  confirmPasswordResetCode,
  requestPasswordResetCode,
  resetPassword,
} from "@/api/auth";
import { ApiError, getApiErrorMessage } from "@/api/client";
import { AuthKeyboardScreen } from "@/features/auth/components/AuthKeyboardScreen";
import { FormInput } from "@/features/auth/components/FormInput";
import { PrimaryButton } from "@/features/auth/components/PrimaryButton";
import { useVerificationCountdown } from "@/features/auth/hooks/useVerificationCountdown";
import {
  EMAIL_MAX_LENGTH,
  PASSWORD_MAX_LENGTH,
  PASSWORD_MIN_LENGTH,
  VERIFICATION_CODE_LENGTH,
  formatRemainingTime,
  isValidEmail,
  isValidPassword,
  isValidVerificationCode,
  normalizeEmail,
} from "@/features/auth/validation";

type PasswordResetStage = "email" | "code" | "password";

export default function ForgotPasswordScreen(): React.JSX.Element {
  const router = useRouter();
  const parameters = useLocalSearchParams<{ email?: string | string[] }>();
  const initialEmail: string = Array.isArray(parameters.email)
    ? parameters.email[0] ?? ""
    : parameters.email ?? "";
  const [stage, setStage] = useState<PasswordResetStage>("email");
  const [email, setEmail] = useState(normalizeEmail(initialEmail));
  const [code, setCode] = useState("");
  const [resetToken, setResetToken] = useState<string | null>(null);
  const [newPassword, setNewPassword] = useState("");
  const [newPasswordConfirmation, setNewPasswordConfirmation] = useState("");
  const { remainingSeconds, setRemainingSeconds, getRemainingSeconds } =
    useVerificationCountdown();
  const [failedCodeAttempts, setFailedCodeAttempts] = useState(0);
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  const handleRequestCode = async (): Promise<void> => {
    if (!isValidEmail(email)) {
      setError("올바른 이메일 주소를 입력해주세요.");
      return;
    }

    setIsSubmitting(true);
    setError("");
    setMessage("");
    try {
      const response = await requestPasswordResetCode(normalizeEmail(email));
      setEmail(normalizeEmail(email));
      setCode("");
      setFailedCodeAttempts(0);
      setRemainingSeconds(response.expiresInSeconds);
      setStage("code");
      setMessage("가입된 이메일이라면 인증 코드를 전송했습니다.");
    } catch (requestError: unknown) {
      setError(
        getApiErrorMessage(
          requestError,
          "인증 코드를 전송하지 못했습니다. 잠시 후 다시 시도해주세요.",
        ),
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleConfirmCode = async (): Promise<void> => {
    if (!isValidVerificationCode(code)) {
      setError("인증 코드 6자리를 입력해주세요.");
      return;
    }
    if (getRemainingSeconds() <= 0) {
      setError("인증 시간이 만료되었습니다. 코드를 다시 요청해주세요.");
      return;
    }

    setIsSubmitting(true);
    setError("");
    try {
      const response = await confirmPasswordResetCode(email, code);
      setFailedCodeAttempts(0);
      setResetToken(response.resetToken);
      setRemainingSeconds(0);
      setMessage("");
      setStage("password");
    } catch (confirmationError: unknown) {
      if (confirmationError instanceof ApiError && confirmationError.status === 400) {
        const nextFailedAttempts: number = failedCodeAttempts + 1;
        setFailedCodeAttempts(nextFailedAttempts);
        if (nextFailedAttempts >= 5) {
          Alert.alert(
            "인증 횟수 초과",
            "인증 코드를 5회 잘못 입력했습니다. 새 인증 코드를 요청해주세요.",
            [
              {
                text: "다시 요청하기",
                onPress: (): void => {
                  setStage("email");
                  setCode("");
                  setRemainingSeconds(0);
                  setFailedCodeAttempts(0);
                  setMessage("");
                  setError("");
                },
              },
            ],
            { cancelable: false },
          );
          return;
        }
      }
      setError(
        getApiErrorMessage(
          confirmationError,
          "인증 코드를 확인하지 못했습니다.",
        ),
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleResetPassword = async (): Promise<void> => {
    if (!resetToken) {
      setError("비밀번호 재설정 인증이 만료되었습니다. 다시 시도해주세요.");
      return;
    }
    if (!isValidPassword(newPassword)) {
      setError(
        `새 비밀번호는 ${PASSWORD_MIN_LENGTH}~${PASSWORD_MAX_LENGTH}자로 입력해주세요.`,
      );
      return;
    }
    if (newPassword !== newPasswordConfirmation) {
      setError("새 비밀번호가 일치하지 않습니다.");
      return;
    }

    setIsSubmitting(true);
    setError("");
    try {
      await resetPassword(resetToken, newPassword);
      setResetToken(null);
      setNewPassword("");
      setNewPasswordConfirmation("");
      Alert.alert(
        "재설정 완료",
        "비밀번호가 변경되었습니다. 새 비밀번호로 로그인해주세요.",
        [{ text: "로그인", onPress: () => router.replace("/login") }],
      );
    } catch (resetError: unknown) {
      setError(
        getApiErrorMessage(
          resetError,
          "비밀번호를 재설정하지 못했습니다. 다시 시도해주세요.",
        ),
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const clearFeedback = (): void => {
    setError("");
    setMessage("");
  };

  const handleBack = (): void => {
    if (router.canGoBack()) {
      router.back();
      return;
    }
    router.replace("/login");
  };

  return (
    <AuthKeyboardScreen>
      <View style={styles.headerRow}>
        <Pressable
          accessibilityLabel="로그인 화면으로 돌아가기"
          accessibilityRole="button"
          disabled={isSubmitting}
          onPress={handleBack}
          style={styles.backButton}
        >
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text style={styles.title}>비밀번호 찾기</Text>
        <View style={styles.headerSide} />
      </View>

      {stage === "email" ? (
        <>
          <Text style={styles.subtitle}>
            가입한 이메일로 비밀번호 재설정 코드를 보내드립니다.
          </Text>
          <View style={styles.form}>
            <FormInput
              autoCapitalize="none"
              autoCorrect={false}
              keyboardType="email-address"
              label="이메일"
              maxLength={EMAIL_MAX_LENGTH}
              onChangeText={(value: string): void => {
                setEmail(value);
                clearFeedback();
              }}
              onSubmitEditing={() => void handleRequestCode()}
              placeholder="user@example.org"
              returnKeyType="send"
              value={email}
            />
            {error ? <Text style={styles.error}>{error}</Text> : null}
          </View>
          <PrimaryButton
            disabled={isSubmitting}
            onPress={handleRequestCode}
            title={isSubmitting ? "전송 중..." : "인증 코드 전송"}
          />
        </>
      ) : null}

      {stage === "code" ? (
        <>
          <Text style={styles.subtitle}>{email}로 전송된 코드를 입력해주세요.</Text>
          <View style={styles.form}>
            <FormInput
              editable={false}
              label="이메일"
              value={email}
            />
            <FormInput
              keyboardType="number-pad"
              label="인증 코드"
              maxLength={VERIFICATION_CODE_LENGTH}
              onChangeText={(value: string): void => {
                setCode(value);
                setError("");
              }}
              onSubmitEditing={() => void handleConfirmCode()}
              placeholder="6자리 인증 코드"
              value={code}
            />
            <Text style={styles.timer}>
              남은 시간 {formatRemainingTime(remainingSeconds)}
            </Text>
            {message ? <Text style={styles.message}>{message}</Text> : null}
            {error ? <Text style={styles.error}>{error}</Text> : null}
          </View>
          <PrimaryButton
            disabled={isSubmitting || remainingSeconds <= 0}
            onPress={handleConfirmCode}
            title={isSubmitting ? "확인 중..." : "인증 확인"}
          />
          {remainingSeconds <= 0 ? (
            <Pressable
              accessibilityRole="button"
              disabled={isSubmitting}
              onPress={() => void handleRequestCode()}
            >
              <Text style={styles.secondaryLink}>인증 코드 다시 받기</Text>
            </Pressable>
          ) : null}
        </>
      ) : null}

      {stage === "password" ? (
        <>
          <Text style={styles.subtitle}>새로 사용할 비밀번호를 입력해주세요.</Text>
          <View style={styles.form}>
            <FormInput
              autoComplete="new-password"
              label="새 비밀번호"
              maxLength={PASSWORD_MAX_LENGTH}
              onChangeText={(value: string): void => {
                setNewPassword(value);
                setError("");
              }}
              placeholder={`${PASSWORD_MIN_LENGTH}~${PASSWORD_MAX_LENGTH}자 비밀번호`}
              secureTextEntry
              value={newPassword}
            />
            <FormInput
              autoComplete="new-password"
              label="새 비밀번호 확인"
              maxLength={PASSWORD_MAX_LENGTH}
              onChangeText={(value: string): void => {
                setNewPasswordConfirmation(value);
                setError("");
              }}
              onSubmitEditing={() => void handleResetPassword()}
              placeholder="새 비밀번호 다시 입력"
              returnKeyType="done"
              secureTextEntry
              value={newPasswordConfirmation}
            />
            {error ? <Text style={styles.error}>{error}</Text> : null}
          </View>
          <PrimaryButton
            disabled={isSubmitting}
            onPress={handleResetPassword}
            title={isSubmitting ? "변경 중..." : "비밀번호 재설정"}
          />
        </>
      ) : null}
    </AuthKeyboardScreen>
  );
}

const styles = StyleSheet.create({
  headerRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  headerSide: { width: 48 },
  backButton: {
    width: 48,
    minHeight: 48,
    alignItems: "flex-start",
    justifyContent: "center",
  },
  backButtonText: { color: "#1E2A20", fontSize: 38, lineHeight: 40 },
  title: { color: "#1E2A20", fontSize: 22, fontWeight: "700" },
  subtitle: {
    marginTop: 20,
    color: "#666666",
    fontSize: 15,
    lineHeight: 22,
    textAlign: "center",
  },
  form: { marginTop: 36, marginBottom: 24 },
  timer: {
    marginTop: -12,
    color: "#D92D20",
    fontSize: 14,
    fontWeight: "600",
  },
  message: { marginTop: 12, color: "#2E7D32", fontSize: 14 },
  error: { marginTop: 12, color: "#D92D20", fontSize: 13 },
  secondaryLink: {
    marginTop: 20,
    color: "#3C9A5F",
    fontSize: 14,
    fontWeight: "600",
    textAlign: "center",
  },
});
