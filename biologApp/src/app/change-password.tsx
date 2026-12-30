import { Redirect, useRouter } from "expo-router";
import { useState } from "react";
import { Alert, Pressable, StyleSheet, Text, View } from "react-native";

import { changePassword } from "@/api/profile";
import { getApiErrorMessage } from "@/api/client";
import { AuthKeyboardScreen } from "@/features/auth/components/AuthKeyboardScreen";
import { FormInput } from "@/features/auth/components/FormInput";
import { PrimaryButton } from "@/features/auth/components/PrimaryButton";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import {
  PASSWORD_MAX_LENGTH,
  PASSWORD_MIN_LENGTH,
  isValidPassword,
} from "@/features/auth/validation";

export default function ChangePasswordScreen(): React.JSX.Element {
  const router = useRouter();
  const { accessToken, invalidateSession, user } = useAuth();
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [newPasswordConfirmation, setNewPasswordConfirmation] = useState("");
  const [error, setError] = useState("");
  const [isSaving, setIsSaving] = useState(false);

  if (!accessToken || !user?.email) {
    return <Redirect href="/profile" />;
  }

  const handleChangePassword = async (): Promise<void> => {
    if (!currentPassword) {
      setError("현재 비밀번호를 입력해주세요.");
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
    if (currentPassword === newPassword) {
      setError("새 비밀번호는 현재 비밀번호와 다르게 입력해주세요.");
      return;
    }

    setIsSaving(true);
    setError("");
    try {
      await changePassword(accessToken, currentPassword, newPassword);
      setCurrentPassword("");
      setNewPassword("");
      setNewPasswordConfirmation("");
      Alert.alert("변경 완료", "새 비밀번호로 다시 로그인해주세요.", [
        {
          text: "확인",
          onPress: (): void => {
            router.dismissTo("/login");
            void invalidateSession(accessToken);
          },
        },
      ], { cancelable: false });
    } catch (changeError: unknown) {
      setError(
        getApiErrorMessage(
          changeError,
          "비밀번호를 변경하지 못했습니다. 잠시 후 다시 시도해주세요.",
          { 401: "현재 비밀번호가 올바르지 않습니다." },
        ),
      );
    } finally {
      setIsSaving(false);
    }
  };

  const clearError = (): void => setError("");

  return (
    <AuthKeyboardScreen>
      <View style={styles.headerRow}>
        <Pressable
          accessibilityLabel="이전 화면으로 돌아가기"
          accessibilityRole="button"
          disabled={isSaving}
          onPress={() => router.back()}
          style={styles.backButton}
        >
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text style={styles.title}>비밀번호 변경</Text>
        <View style={styles.headerSide} />
      </View>
      <Text style={styles.subtitle}>
        계정 보호를 위해 현재 비밀번호를 다시 확인합니다.
      </Text>
      <View style={styles.form}>
        <FormInput
          autoComplete="current-password"
          label="현재 비밀번호"
          maxLength={PASSWORD_MAX_LENGTH}
          onChangeText={(value: string): void => {
            setCurrentPassword(value);
            clearError();
          }}
          placeholder="현재 비밀번호"
          secureTextEntry
          value={currentPassword}
        />
        <FormInput
          autoComplete="new-password"
          label="새 비밀번호"
          maxLength={PASSWORD_MAX_LENGTH}
          onChangeText={(value: string): void => {
            setNewPassword(value);
            clearError();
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
            clearError();
          }}
          onSubmitEditing={() => void handleChangePassword()}
          placeholder="새 비밀번호 다시 입력"
          returnKeyType="done"
          secureTextEntry
          value={newPasswordConfirmation}
        />
        {error ? <Text style={styles.error}>{error}</Text> : null}
      </View>
      <PrimaryButton
        disabled={isSaving}
        onPress={handleChangePassword}
        title={isSaving ? "변경 중..." : "비밀번호 변경"}
      />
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
  error: { marginTop: -8, color: "#D92D20", fontSize: 13 },
});
