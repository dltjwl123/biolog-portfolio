import { useState } from "react";
import {
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";

import { ApiError } from "@/api/client";

interface ProfileDeactivationSectionProps {
  nickname: string;
  onConfirm: (nickname: string) => Promise<void>;
}

export function ProfileDeactivationSection({
  nickname,
  onConfirm,
}: ProfileDeactivationSectionProps): React.JSX.Element {
  const [isVisible, setIsVisible] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [confirmationNickname, setConfirmationNickname] = useState("");
  const [error, setError] = useState("");

  const nicknameMatches = confirmationNickname === nickname;

  const open = (): void => {
    setConfirmationNickname("");
    setError("");
    setIsVisible(true);
  };

  const close = (): void => {
    if (isSubmitting) {
      return;
    }
    setIsVisible(false);
    setConfirmationNickname("");
    setError("");
  };

  const submit = async (): Promise<void> => {
    if (!nicknameMatches || isSubmitting) {
      return;
    }

    setIsSubmitting(true);
    setError("");
    try {
      await onConfirm(confirmationNickname);
    } catch (submissionError: unknown) {
      setError(
        submissionError instanceof ApiError
          ? submissionError.message
          : "탈퇴하지 못했습니다. 잠시 후 다시 시도해주세요.",
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <View style={styles.section}>
      <Pressable
        accessibilityRole="button"
        onPress={open}
        style={({ pressed }) => [
          styles.openButton,
          pressed ? styles.pressed : null,
        ]}
      >
        <Text style={styles.openButtonText}>탈퇴하기</Text>
      </Pressable>

      <Modal
        animationType="fade"
        onRequestClose={close}
        statusBarTranslucent
        transparent
        visible={isVisible}
      >
        <KeyboardAvoidingView
          behavior={Platform.OS === "ios" ? "padding" : undefined}
          style={styles.backdrop}
        >
          <Pressable
            accessibilityLabel="탈퇴 확인 창 닫기"
            disabled={isSubmitting}
            onPress={close}
            style={StyleSheet.absoluteFill}
          />
          <View accessibilityViewIsModal style={styles.dialog}>
            <Text style={styles.title}>정말 탈퇴하시겠습니까?</Text>
            <Text style={styles.description}>
              탈퇴하려면 현재 닉네임을 정확히 입력해주세요.
            </Text>
            <TextInput
              accessibilityLabel="탈퇴 확인 닉네임"
              autoCapitalize="none"
              autoCorrect={false}
              editable={!isSubmitting}
              onChangeText={(value: string): void => {
                setConfirmationNickname(value);
                setError("");
              }}
              placeholder={nickname}
              placeholderTextColor="#98A19A"
              style={styles.input}
              value={confirmationNickname}
            />
            {error ? <Text style={styles.error}>{error}</Text> : null}
            <View style={styles.actions}>
              <Pressable
                accessibilityRole="button"
                disabled={isSubmitting}
                onPress={close}
                style={({ pressed }) => [
                  styles.actionButton,
                  styles.cancelButton,
                  pressed ? styles.pressed : null,
                ]}
              >
                <Text style={styles.cancelText}>취소</Text>
              </Pressable>
              <Pressable
                accessibilityRole="button"
                disabled={!nicknameMatches || isSubmitting}
                onPress={() => void submit()}
                style={({ pressed }) => [
                  styles.actionButton,
                  styles.confirmButton,
                  (!nicknameMatches || isSubmitting) && styles.disabledButton,
                  pressed ? styles.pressed : null,
                ]}
              >
                <Text style={styles.confirmText}>
                  {isSubmitting ? "탈퇴 중..." : "탈퇴하기"}
                </Text>
              </Pressable>
            </View>
          </View>
        </KeyboardAvoidingView>
      </Modal>
    </View>
  );
}

const styles = StyleSheet.create({
  section: { width: "100%" },
  openButton: {
    width: "100%",
    minHeight: 44,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: 24,
    borderWidth: 1,
    borderColor: "#D92D20",
    borderRadius: 10,
    backgroundColor: "#FFFFFF",
  },
  openButtonText: { color: "#D92D20", fontSize: 14, fontWeight: "700" },
  pressed: { opacity: 0.7 },
  backdrop: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: 24,
    backgroundColor: "rgba(20, 28, 22, 0.55)",
  },
  dialog: {
    width: "100%",
    maxWidth: 420,
    padding: 24,
    borderRadius: 18,
    backgroundColor: "#FFFFFF",
  },
  title: { color: "#1E2A20", fontSize: 20, fontWeight: "800" },
  description: { marginTop: 10, color: "#59625B", fontSize: 14, lineHeight: 21 },
  input: {
    minHeight: 48,
    marginTop: 20,
    paddingHorizontal: 14,
    borderWidth: 1,
    borderColor: "#CDD6CF",
    borderRadius: 10,
    color: "#1E2A20",
    fontSize: 16,
    backgroundColor: "#FAFCFA",
  },
  error: { marginTop: 10, color: "#D92D20", fontSize: 13 },
  actions: { flexDirection: "row", gap: 10, marginTop: 24 },
  actionButton: {
    flex: 1,
    minHeight: 46,
    alignItems: "center",
    justifyContent: "center",
    borderRadius: 10,
  },
  cancelButton: { borderWidth: 1, borderColor: "#CDD6CF" },
  confirmButton: { backgroundColor: "#D92D20" },
  disabledButton: { opacity: 0.35 },
  cancelText: { color: "#475149", fontSize: 15, fontWeight: "700" },
  confirmText: { color: "#FFFFFF", fontSize: 15, fontWeight: "700" },
});
