import { Pressable, StyleSheet, Text, View } from "react-native";

import type { ObservationVisibility } from "@/api/observations";

interface VisibilityOption {
  description: string;
  label: string;
  value: ObservationVisibility;
}

const OPTIONS: readonly VisibilityOption[] = [
  {
    value: "public",
    label: "공개",
    description: "기록과 정확한 위치를 공개합니다.",
  },
  {
    value: "obscured",
    label: "위치 흐림",
    description: "기록은 공개하고, 다른 사용자에게는 4km × 4km 범위의 임의 위치를 표시합니다.",
  },
  {
    value: "private",
    label: "비공개",
    description: "나만 이 관찰 기록을 볼 수 있습니다.",
  },
] as const;

interface ObservationVisibilitySelectorProps {
  disabled?: boolean;
  onChange: (visibility: ObservationVisibility) => void;
  value: ObservationVisibility;
}

export function ObservationVisibilitySelector({
  disabled = false,
  onChange,
  value,
}: ObservationVisibilitySelectorProps): React.JSX.Element {
  return (
    <View accessibilityRole="radiogroup" style={styles.container}>
      {OPTIONS.map((option: VisibilityOption) => {
        const selected: boolean = value === option.value;
        return (
          <Pressable
            accessibilityLabel={`${option.label}. ${option.description}`}
            accessibilityRole="radio"
            accessibilityState={{ checked: selected, disabled }}
            disabled={disabled}
            key={option.value}
            onPress={(): void => onChange(option.value)}
            style={({ pressed }) => [
              styles.option,
              selected ? styles.optionSelected : null,
              pressed ? styles.optionPressed : null,
              disabled ? styles.optionDisabled : null,
            ]}
          >
            <View style={[styles.radio, selected ? styles.radioSelected : null]}>
              {selected ? <View style={styles.radioDot} /> : null}
            </View>
            <View style={styles.copy}>
              <Text style={[styles.label, selected ? styles.labelSelected : null]}>
                {option.label}
              </Text>
              <Text style={styles.description}>{option.description}</Text>
            </View>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { gap: 8 },
  option: {
    minHeight: 64,
    flexDirection: "row",
    alignItems: "center",
    gap: 12,
    paddingHorizontal: 14,
    paddingVertical: 12,
    borderWidth: 1,
    borderColor: "#DCE5D8",
    borderRadius: 14,
    backgroundColor: "#FFFFFF",
  },
  optionSelected: { borderColor: "#3C9A5F", backgroundColor: "#F1F8F2" },
  optionPressed: { opacity: 0.82 },
  optionDisabled: { opacity: 0.55 },
  radio: {
    width: 22,
    height: 22,
    alignItems: "center",
    justifyContent: "center",
    borderWidth: 2,
    borderColor: "#AAB7AB",
    borderRadius: 11,
    backgroundColor: "#FFFFFF",
  },
  radioSelected: { borderColor: "#287A3F" },
  radioDot: { width: 10, height: 10, borderRadius: 5, backgroundColor: "#287A3F" },
  copy: { flex: 1 },
  label: { color: "#27392B", fontSize: 15, fontWeight: "700" },
  labelSelected: { color: "#205F32" },
  description: { marginTop: 3, color: "#667368", fontSize: 12, lineHeight: 17 },
});
