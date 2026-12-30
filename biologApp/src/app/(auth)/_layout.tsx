import { Stack } from "expo-router";
import { useEffect } from "react";
import { BackHandler, Platform } from "react-native";

import { cancelAuthentication } from "@/features/auth/navigation";

export default function AuthLayout() {
  useEffect((): (() => void) | undefined => {
    if (Platform.OS !== "android") {
      return undefined;
    }
    const subscription = BackHandler.addEventListener(
      "hardwareBackPress",
      (): boolean => {
        cancelAuthentication();
        return true;
      },
    );
    return (): void => subscription.remove();
  }, []);

  return <Stack screenOptions={{ headerShown: false }} />;
}
