import { useEffect, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  Keyboard,
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import { getApiErrorMessage } from "@/api/client";
import {
  createReport,
  type ReportReason,
  type ReportTargetType,
} from "@/api/reports";

const DESCRIPTION_MAX_LENGTH = 500;
const REASONS: readonly { label: string; value: ReportReason }[] = [
  { label: "부적절한 이미지", value: "INAPPROPRIATE_IMAGE" },
  { label: "욕설·혐오", value: "ABUSE_OR_HATE" },
  { label: "괴롭힘", value: "HARASSMENT" },
  { label: "허위·스팸", value: "FALSE_OR_SPAM" },
  { label: "개인정보 노출", value: "PERSONAL_INFORMATION" },
  { label: "기타", value: "OTHER" },
];

interface ReportDialogProps {
  accessToken: string;
  onClose: () => void;
  targetId: string;
  targetLabel: string;
  targetType: ReportTargetType;
  visible: boolean;
}

export function ReportDialog({
  accessToken,
  onClose,
  targetId,
  targetLabel,
  targetType,
  visible,
}: ReportDialogProps): React.JSX.Element {
  const insets = useSafeAreaInsets();
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [description, setDescription] = useState<string>("");
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [isKeyboardVisible, setIsKeyboardVisible] = useState<boolean>(false);

  useEffect(() => {
    const showSubscription = Keyboard.addListener("keyboardDidShow", () => {
      setIsKeyboardVisible(true);
    });
    const hideSubscription = Keyboard.addListener("keyboardDidHide", () => {
      setIsKeyboardVisible(false);
    });

    return () => {
      showSubscription.remove();
      hideSubscription.remove();
    };
  }, []);

  const close = (): void => {
    if (isSubmitting) {
      return;
    }
    setReason(null);
    setDescription("");
    onClose();
  };

  const submit = async (): Promise<void> => {
    if (!reason || isSubmitting) {
      return;
    }
    setIsSubmitting(true);
    try {
      await createReport({
        accessToken,
        targetType,
        targetId,
        reason,
        description,
      });
      setReason(null);
      setDescription("");
      setIsSubmitting(false);
      onClose();
      Alert.alert("신고 접수 완료", "검토 후 필요한 조치를 진행하겠습니다.");
    } catch (error: unknown) {
      Alert.alert(
        "신고하지 못했어요",
        getApiErrorMessage(error, "잠시 후 다시 시도해주세요."),
      );
      setIsSubmitting(false);
    }
  };

  return (
    <Modal
      animationType="slide"
      onRequestClose={close}
      transparent
      visible={visible}
    >
      <KeyboardAvoidingView
        behavior={Platform.OS === "ios" ? "padding" : "height"}
        enabled={Platform.OS !== "web"}
        style={styles.keyboardAvoidingView}
      >
        <View style={styles.backdrop}>
          <Pressable onPress={close} style={StyleSheet.absoluteFill} />
          <View
            style={[
              styles.sheet,
              { paddingBottom: isKeyboardVisible ? 0 : insets.bottom + 20 },
            ]}
          >
            <View style={styles.header}>
              <Text style={styles.title}>{targetLabel} 신고</Text>
              <Pressable
                accessibilityLabel="신고 창 닫기"
                accessibilityRole="button"
                disabled={isSubmitting}
                onPress={close}
                style={styles.closeButton}
              >
                <Text style={styles.closeButtonText}>×</Text>
              </Pressable>
            </View>
            <ScrollView
              contentContainerStyle={styles.content}
              keyboardDismissMode={Platform.OS === "ios" ? "interactive" : "on-drag"}
              keyboardShouldPersistTaps="handled"
            >
              <Text style={styles.guide}>신고 사유를 선택해 주세요.</Text>
              <View style={styles.reasons}>
                {REASONS.map((item) => (
                  <Pressable
                    accessibilityRole="radio"
                    accessibilityState={{ checked: reason === item.value }}
                    key={item.value}
                    onPress={() => setReason(item.value)}
                    style={[
                      styles.reasonButton,
                      reason === item.value ? styles.reasonButtonSelected : null,
                    ]}
                  >
                    <Text
                      style={[
                        styles.reasonText,
                        reason === item.value ? styles.reasonTextSelected : null,
                      ]}
                    >
                      {item.label}
                    </Text>
                  </Pressable>
                ))}
              </View>
              <TextInput
                maxLength={DESCRIPTION_MAX_LENGTH}
                multiline
                onChangeText={setDescription}
                placeholder="추가 설명 (선택)"
                style={styles.input}
                textAlignVertical="top"
                value={description}
              />
              <Text style={styles.count}>
                {description.length}/{DESCRIPTION_MAX_LENGTH}
              </Text>
              <Pressable
                disabled={!reason || isSubmitting}
                onPress={() => void submit()}
                style={[
                  styles.submitButton,
                  !reason || isSubmitting ? styles.disabled : null,
                ]}
              >
                {isSubmitting ? (
                  <ActivityIndicator color="#FFFFFF" size="small" />
                ) : (
                  <Text style={styles.submitText}>신고하기</Text>
                )}
              </Pressable>
            </ScrollView>
          </View>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  keyboardAvoidingView: { flex: 1 },
  backdrop: { flex: 1, justifyContent: "flex-end", backgroundColor: "rgba(15, 30, 19, 0.48)" },
  sheet: { maxHeight: "88%", borderTopLeftRadius: 22, borderTopRightRadius: 22, backgroundColor: "#FFFFFF" },
  header: { minHeight: 58, flexDirection: "row", alignItems: "center", borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: "#DCE7DE", paddingLeft: 20 },
  title: { flex: 1, color: "#18351F", fontSize: 18, fontWeight: "800" },
  closeButton: { width: 58, height: 58, alignItems: "center", justifyContent: "center" },
  closeButtonText: { color: "#526158", fontSize: 30 },
  content: { gap: 12, padding: 20 },
  guide: { color: "#4F6254", fontSize: 14 },
  reasons: { flexDirection: "row", flexWrap: "wrap", gap: 8 },
  reasonButton: { borderWidth: 1, borderColor: "#C9D8CC", borderRadius: 18, paddingHorizontal: 14, paddingVertical: 9 },
  reasonButtonSelected: { borderColor: "#287A3F", backgroundColor: "#E4F2E7" },
  reasonText: { color: "#526158", fontSize: 13, fontWeight: "700" },
  reasonTextSelected: { color: "#287A3F" },
  input: { minHeight: 110, borderWidth: 1, borderColor: "#D7E2D9", borderRadius: 12, padding: 12, color: "#18351F", fontSize: 14 },
  count: { color: "#718077", fontSize: 11, textAlign: "right" },
  submitButton: { minHeight: 48, alignItems: "center", justifyContent: "center", borderRadius: 12, backgroundColor: "#B13B32" },
  submitText: { color: "#FFFFFF", fontSize: 14, fontWeight: "800" },
  disabled: { opacity: 0.45 },
});
