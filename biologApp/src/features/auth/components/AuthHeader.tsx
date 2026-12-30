import { StyleSheet, Text } from "react-native";

interface AuthHeaderProps {
  title: string;
  subtitle: string;
}

export function AuthHeader({ title, subtitle }: AuthHeaderProps) {
  return (
    <>
      <Text style={styles.title}>{title}</Text>
      <Text style={styles.subtitle}>{subtitle}</Text>
    </>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 30, fontWeight: "700" },
  subtitle: { marginTop: 12, color: "#666666", fontSize: 16, lineHeight: 24 },
});
