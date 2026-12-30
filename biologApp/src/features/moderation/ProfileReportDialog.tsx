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
  createProfileReport,
  type ProfileReportField,
  type ProfileReportReason,
} from "@/api/profileReports";

const DESCRIPTION_MAX_LENGTH = 500;
const REASONS: readonly { label: string; value: ProfileReportReason }[] = [
  { label: "부적절한 이미지", value: "INAPPROPRIATE_IMAGE" },
  { label: "욕설·혐오", value: "ABUSE_OR_HATE" },
  { label: "괴롭힘", value: "HARASSMENT" },
  { label: "허위·스팸", value: "FALSE_OR_SPAM" },
  { label: "개인정보 노출", value: "PERSONAL_INFORMATION" },
  { label: "기타", value: "OTHER" },
];

interface ProfileReportDialogProps {
  accessToken: string;
  hasProfilePhoto: boolean;
  onClose: () => void;
  userId: number;
  visible: boolean;
}

export function ProfileReportDialog({
  accessToken,
  hasProfilePhoto,
  onClose,
  userId,
  visible,
}: ProfileReportDialogProps): React.JSX.Element {
  const insets = useSafeAreaInsets();
  const [field, setField] = useState<ProfileReportField | null>(null);
  const [reason, setReason] = useState<ProfileReportReason | null>(null);
  const [description, setDescription] = useState<string>("");
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [isKeyboardVisible, setIsKeyboardVisible] = useState<boolean>(false);

  useEffect((): (() => void) => {
    const showSubscription = Keyboard.addListener("keyboardDidShow", (): void => {
      setIsKeyboardVisible(true);
    });
    const hideSubscription = Keyboard.addListener("keyboardDidHide", (): void => {
      setIsKeyboardVisible(false);
    });

    return (): void => {
      showSubscription.remove();
      hideSubscription.remove();
    };
  }, []);

  const reset = (): void => {
    setField(null);
    setReason(null);
    setDescription("");
  };

  const close = (): void => {
    if (isSubmitting) {
      return;
    }
    reset();
    onClose();
  };

  const submit = async (): Promise<void> => {
    if (!field || !reason || isSubmitting) {
      return;
    }
    setIsSubmitting(true);
    try {
      await createProfileReport({
        accessToken,
        userId,
        field,
        reason,
        description,
      });
      reset();
      setIsSubmitting(false);
      onClose();
      Alert.alert("신고 접수 완료", "검토 후 해당 프로필 항목에 필요한 조치를 진행하겠습니다.");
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
              <Text style={styles.title}>프로필 신고</Text>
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
              <Text style={styles.guide}>문제가 있는 프로필 항목을 선택해 주세요.</Text>
              <View style={styles.fields}>
                <Pressable
                  accessibilityRole="radio"
                  accessibilityState={{ checked: field === "NICKNAME" }}
                  onPress={(): void => setField("NICKNAME")}
                  style={[
                    styles.fieldButton,
                    field === "NICKNAME" ? styles.fieldButtonSelected : null,
                  ]}
                >
                  <Text
                    style={[
                      styles.fieldText,
                      field === "NICKNAME" ? styles.fieldTextSelected : null,
                    ]}
                  >
                    닉네임
                  </Text>
                </Pressable>
                {hasProfilePhoto ? (
                  <Pressable
                    accessibilityRole="radio"
                    accessibilityState={{ checked: field === "PHOTO" }}
                    onPress={(): void => setField("PHOTO")}
                    style={[
                      styles.fieldButton,
                      field === "PHOTO" ? styles.fieldButtonSelected : null,
                    ]}
                  >
                    <Text
                      style={[
                        styles.fieldText,
                        field === "PHOTO" ? styles.fieldTextSelected : null,
                      ]}
                    >
                      프로필 사진
                    </Text>
                  </Pressable>
                ) : null}
              </View>
              <Text style={styles.guide}>신고 사유를 선택해 주세요.</Text>
              <View style={styles.reasons}>
                {REASONS.map((item) => (
                  <Pressable
                    accessibilityRole="radio"
                    accessibilityState={{ checked: reason === item.value }}
                    key={item.value}
                    onPress={(): void => setReason(item.value)}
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
                disabled={!field || !reason || isSubmitting}
                onPress={(): void => void submit()}
                style={[
                  styles.submitButton,
                  !field || !reason || isSubmitting ? styles.disabled : null,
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
  fields: { flexDirection: "row", gap: 8 },
  fieldButton: { flex: 1, alignItems: "center", borderWidth: 1, borderColor: "#C9D8CC", borderRadius: 12, paddingHorizontal: 14, paddingVertical: 12 },
  fieldButtonSelected: { borderColor: "#287A3F", backgroundColor: "#E4F2E7" },
  fieldText: { color: "#526158", fontSize: 14, fontWeight: "700" },
  fieldTextSelected: { color: "#287A3F" },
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
