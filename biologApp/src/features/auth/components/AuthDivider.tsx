import { StyleSheet, Text, View } from "react-native";

export function AuthDivider() {
  return (
    <View style={styles.container}>
      <View style={styles.line} />
      <Text style={styles.text}>또는</Text>
      <View style={styles.line} />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { marginVertical: 28, flexDirection: "row", alignItems: "center" },
  line: { flex: 1, height: 1, backgroundColor: "#E5E5E5" },
  text: { marginHorizontal: 12, color: "#888888" },
});
