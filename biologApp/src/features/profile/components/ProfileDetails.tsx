import { StyleSheet, Text, TextInput, View } from "react-native";

import { PrimaryButton } from "@/features/auth/components/PrimaryButton";
import { ProfileDescriptionField } from "@/features/profile/components/ProfileDescriptionField";
import { ProfileVisibilityField } from "@/features/profile/components/ProfileVisibilityField";

interface ProfileDescriptionProps {
  description: string;
}

export function ProfileDescription({
  description,
}: ProfileDescriptionProps): React.JSX.Element {
  return (
    <View style={styles.descriptionCard}>
      <Text style={styles.sectionLabel}>소개</Text>
      <Text
        style={description ? styles.description : styles.emptyDescription}
      >
        {description || "아직 작성한 소개가 없습니다."}
      </Text>
    </View>
  );
}

interface ProfileEditFormProps {
  description: string;
  isActivityInvisible: boolean;
  isSaving: boolean;
  nickname: string;
  onChangeDescription: (description: string) => void;
  onChangeNickname: (nickname: string) => void;
  onActivityVisibilityChange: (isActivityInvisible: boolean) => void;
  onSave: () => void | Promise<void>;
}

export function ProfileEditForm({
  description,
  isActivityInvisible,
  isSaving,
  nickname,
  onChangeDescription,
  onChangeNickname,
  onActivityVisibilityChange,
  onSave,
}: ProfileEditFormProps): React.JSX.Element {
  return (
    <>
      <View style={styles.nicknameCard}>
        <Text style={styles.sectionLabel}>닉네임</Text>
        <TextInput
          autoCapitalize="none"
          editable={!isSaving}
          maxLength={20}
          onChangeText={onChangeNickname}
          placeholder="닉네임을 입력해주세요."
          style={styles.nicknameInput}
          value={nickname}
        />
        <Text style={styles.nicknameGuide}>2~20자로 입력해주세요.</Text>
      </View>
      <View style={styles.descriptionCard}>
        <ProfileDescriptionField
          onChangeText={onChangeDescription}
          value={description}
        />
      </View>
      <View style={styles.visibilityField}>
        <ProfileVisibilityField
          disabled={isSaving}
          isActivityInvisible={isActivityInvisible}
          onChange={onActivityVisibilityChange}
        />
      </View>
      <View style={styles.saveButton}>
        <PrimaryButton
          disabled={isSaving}
          onPress={onSave}
          title={isSaving ? "저장 중..." : "저장하기"}
        />
      </View>
    </>
  );
}

const styles = StyleSheet.create({
  nicknameCard: {
    width: "100%",
    marginTop: 32,
    padding: 20,
    borderRadius: 16,
    borderWidth: 1,
    borderColor: "#E0E7E1",
    backgroundColor: "#FFFFFF",
  },
  nicknameInput: {
    minHeight: 44,
    marginTop: 10,
    paddingHorizontal: 12,
    borderWidth: 1,
    borderColor: "#CCD8CE",
    borderRadius: 10,
    color: "#252D27",
    fontSize: 16,
  },
  nicknameGuide: { marginTop: 6, color: "#7B867D", fontSize: 12 },
  descriptionCard: {
    width: "100%",
    marginTop: 32,
    padding: 20,
    borderRadius: 16,
    borderWidth: 1,
    borderColor: "#E0E7E1",
    backgroundColor: "#FFFFFF",
  },
  sectionLabel: { color: "#475149", fontSize: 14, fontWeight: "700" },
  description: {
    marginTop: 12,
    color: "#252D27",
    fontSize: 16,
    lineHeight: 24,
  },
  emptyDescription: {
    marginTop: 12,
    color: "#98A19A",
    fontSize: 15,
    lineHeight: 23,
  },
  visibilityField: { width: "100%", marginTop: 16 },
  saveButton: { width: "100%", marginTop: 24 },
});
