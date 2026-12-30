import { useEffect } from "react";
import { Alert, Pressable, StyleSheet, Text, View } from "react-native";

import { FormInput } from "@/features/auth/components/FormInput";
import { useEmailVerification } from "@/features/auth/hooks/useEmailVerification";
import type { EmailVerificationPurpose } from "@/features/auth/hooks/useEmailVerification";
import {
  EMAIL_MAX_LENGTH,
  VERIFICATION_CODE_LENGTH,
  formatRemainingTime,
  isValidEmail,
  isValidVerificationCode,
  normalizeEmail,
} from "@/features/auth/validation";

interface EmailVerificationFieldsProps {
  email: string;
  emailError: string;
  onEmailChange: (value: string) => void;
  onVerifiedChange: (verified: boolean) => void;
  label?: string;
  purpose?: EmailVerificationPurpose;
}

export function EmailVerificationFields({
  email,
  emailError,
  onEmailChange,
  onVerifiedChange,
  label = "이메일",
  purpose = "email-signup",
}: EmailVerificationFieldsProps) {
  const verification = useEmailVerification(email, purpose);
  const emailValid = isValidEmail(email);
  const codeValid = isValidVerificationCode(verification.code);
  const codeError =
    verification.code.length > 0 && !codeValid
      ? "인증 코드 6자리를 입력해주세요."
      : verification.codeError;

  useEffect(() => {
    onVerifiedChange(verification.verified);
  }, [onVerifiedChange, verification.verified]);

  useEffect((): void => {
    if (!verification.attemptLimitReached) {
      return;
    }
    Alert.alert(
      "인증 횟수 초과",
      "인증 코드를 5회 잘못 입력했습니다. 새 인증 코드를 요청해주세요.",
      [
        {
          text: "다시 요청하기",
          onPress: verification.resetAfterAttemptLimit,
        },
      ],
      { cancelable: false },
    );
  }, [verification.attemptLimitReached, verification.resetAfterAttemptLimit]);

  const handleEmailChange = (value: string): void => {
    if (normalizeEmail(value) !== normalizeEmail(email)) {
      verification.resetForEmail(value);
      onVerifiedChange(false);
    }
    onEmailChange(value);
  };

  return (
    <>
      <FormInput
        autoCapitalize="none"
        autoCorrect={false}
        error={emailError || verification.requestError}
        keyboardType="email-address"
        label={label}
        maxLength={EMAIL_MAX_LENGTH}
        onChangeText={handleEmailChange}
        placeholder="user@example.org"
        value={email}
      />
      {!verification.verified ? (
        <Pressable
          accessibilityRole="button"
          accessibilityState={{ disabled: !emailValid || verification.isBusy }}
          disabled={!emailValid || verification.isBusy}
          onPress={verification.send}
          style={({ pressed }) => [
            styles.button,
            !emailValid || verification.isBusy ? styles.disabled : null,
            pressed && emailValid && !verification.isBusy ? styles.pressed : null,
          ]}
        >
          <Text style={styles.buttonText}>
            {verification.isSending
              ? "전송 중..."
              : verification.requested
                ? "인증 코드 재전송"
                : "인증 코드 전송"}
          </Text>
        </Pressable>
      ) : null}

      {verification.requested || verification.verified ? (
        <View style={styles.section}>
          <FormInput
            editable={!verification.verified && !verification.isBusy}
            error={codeError}
            keyboardType="number-pad"
            label="인증 코드"
            maxLength={VERIFICATION_CODE_LENGTH}
            onChangeText={verification.setCode}
            placeholder="6자리 인증 코드"
            value={verification.code}
          />
          {verification.verified ? (
            <Text style={styles.success}>이메일 인증이 완료되었습니다.</Text>
          ) : (
            <>
              <Text style={styles.timer}>
                남은 시간 {formatRemainingTime(verification.remainingSeconds)}
              </Text>
              <Pressable
                accessibilityRole="button"
                accessibilityState={{
                  disabled:
                    !codeValid ||
                    verification.remainingSeconds <= 0 ||
                    verification.isBusy,
                }}
                disabled={
                  !codeValid ||
                  verification.remainingSeconds <= 0 ||
                  verification.isBusy
                }
                onPress={verification.confirm}
                style={({ pressed }) => [
                  styles.confirmButton,
                  !codeValid ||
                  verification.remainingSeconds <= 0 ||
                  verification.isBusy
                    ? styles.disabled
                    : null,
                  pressed ? styles.pressed : null,
                ]}
              >
                <Text style={styles.buttonText}>
                  {verification.isConfirming ? "확인 중..." : "인증 확인"}
                </Text>
              </Pressable>
            </>
          )}
          {verification.message && !verification.verified ? (
            <Text style={styles.message}>{verification.message}</Text>
          ) : null}
        </View>
      ) : null}
    </>
  );
}

const styles = StyleSheet.create({
  button: {
    height: 48,
    marginTop: -12,
    marginBottom: 20,
    borderRadius: 12,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#E8F5E9",
  },
  confirmButton: {
    height: 48,
    marginBottom: 12,
    borderWidth: 1,
    borderColor: "#4CAF50",
    borderRadius: 12,
    alignItems: "center",
    justifyContent: "center",
  },
  buttonText: { color: "#2E7D32", fontSize: 15, fontWeight: "700" },
  section: { marginBottom: 8 },
  timer: {
    marginTop: -12,
    marginBottom: 12,
    color: "#D92D20",
    fontSize: 14,
    fontWeight: "600",
  },
  success: {
    marginTop: -12,
    marginBottom: 12,
    color: "#2E7D32",
    fontSize: 14,
    fontWeight: "600",
  },
  message: { marginTop: -4, marginBottom: 12, color: "#2E7D32", fontSize: 14 },
  disabled: { opacity: 0.5 },
  pressed: { opacity: 0.8 },
});
