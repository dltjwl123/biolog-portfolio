import { Redirect, router, useLocalSearchParams } from "expo-router";
import { StyleSheet } from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";

import { UserProfileView } from "@/features/profile/components/UserProfileView";
import { firstRouteParameter } from "@/utils/routeParams";

export default function UserProfileRoute(): React.JSX.Element {
  const parameters = useLocalSearchParams<{ userId?: string | string[] }>();
  const userIdParameter: string | null = firstRouteParameter(parameters.userId);
  const userId: number = Number(userIdParameter);

  if (!Number.isInteger(userId) || userId <= 0) {
    return <Redirect href="/" />;
  }

  return (
    <SafeAreaView style={styles.safeArea}>
      <UserProfileView
        onBack={(): void => router.back()}
        title="프로필"
        userId={userId}
      />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: "#F3F6F3" },
});
