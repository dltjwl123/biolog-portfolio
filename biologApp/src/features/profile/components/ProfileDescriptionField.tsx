import { StyleSheet, Text, TextInput, View } from "react-native";

import {
  DESCRIPTION_MAX_LENGTH,
  countUnicodeCharacters,
  limitDescription,
} from "@/features/auth/validation";

interface ProfileDescriptionFieldProps {
  value: string;
  onChangeText: (value: string) => void;
}

export function ProfileDescriptionField({
  value,
  onChangeText,
}: ProfileDescriptionFieldProps): React.JSX.Element {
  const characterCount = countUnicodeCharacters(value);

  return (
    <View>
      <View style={styles.labelRow}>
        <Text style={styles.label}>소개</Text>
        <Text style={styles.counter}>
          {characterCount}/{DESCRIPTION_MAX_LENGTH}
        </Text>
      </View>
      <TextInput
        accessibilityLabel="소개"
        multiline
        onChangeText={(nextValue: string): void => {
          onChangeText(limitDescription(nextValue));
        }}
        placeholder="나와 자연 관찰에 대해 소개해주세요."
        placeholderTextColor="#98A29A"
        style={styles.input}
        textAlignVertical="top"
        value={value}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  labelRow: {
    flexDirection: "row",
    justifyContent: "space-between",
    alignItems: "center",
    marginBottom: 8,
  },
  label: { color: "#333333", fontSize: 14, fontWeight: "600" },
  counter: { color: "#7A857C", fontSize: 13 },
  input: {
    minHeight: 128,
    borderWidth: 1,
    borderColor: "#DDDDDD",
    borderRadius: 12,
    paddingHorizontal: 16,
    paddingVertical: 14,
    backgroundColor: "#FFFFFF",
    color: "#222222",
    fontSize: 16,
    lineHeight: 23,
  },
});
