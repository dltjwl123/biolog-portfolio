import { StyleSheet, Switch, Text, View } from "react-native";

interface ProfileVisibilityFieldProps {
  disabled?: boolean;
  isActivityInvisible: boolean;
  onChange: (isActivityInvisible: boolean) => void;
}

export function ProfileVisibilityField({
  disabled = false,
  isActivityInvisible,
  onChange,
}: ProfileVisibilityFieldProps): React.JSX.Element {
  return (
    <View style={styles.container}>
      <View style={styles.copy}>
        <Text style={styles.label}>내 도감 및 활동 내역 비공개</Text>
        <Text style={styles.description}>
          켜면 다른 사용자에게 내 도감과 활동 내역을 공개하지 않습니다.
        </Text>
      </View>
      <Switch
        accessibilityLabel="내 도감 및 활동 내역 비공개"
        disabled={disabled}
        onValueChange={onChange}
        trackColor={{ false: "#CBD3CC", true: "#82C995" }}
        value={isActivityInvisible}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: "100%",
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: 16,
    padding: 16,
    borderWidth: 1,
    borderColor: "#E0E7E1",
    borderRadius: 14,
    backgroundColor: "#FFFFFF",
  },
  copy: { flex: 1 },
  label: { color: "#252D27", fontSize: 15, fontWeight: "700" },
  description: {
    marginTop: 6,
    color: "#6F7971",
    fontSize: 12,
    lineHeight: 18,
  },
});
