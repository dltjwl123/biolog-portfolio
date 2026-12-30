import { Stack, usePathname } from "expo-router";
import * as SplashScreen from "expo-splash-screen";
import { useEffect } from "react";
import { StyleSheet, View } from "react-native";

import {
  AppLaunchProvider,
  useAppLaunch,
} from "@/features/app-launch/contexts/AppLaunchContext";
import { AppUpdateManager } from "@/features/app-update/components/AppUpdateManager";
import {
  AuthProvider,
  useAuth,
} from "@/features/auth/contexts/AuthContext";
import { RegistrationDraftProvider } from "@/features/auth/contexts/RegistrationDraftContext";
import { PushNotificationManager } from "@/features/notifications/components/PushNotificationManager";

void SplashScreen.preventAutoHideAsync();

function RootNavigator(): React.JSX.Element | null {
  const { isAuthenticated, isLoading } = useAuth();
  const { isInitialHomeReady } = useAppLaunch();
  const pathname = usePathname();

  useEffect((): (() => void) | void => {
    const isScreenReady =
      pathname === "/home" ? isInitialHomeReady : pathname !== "/";
    if (isLoading || !isScreenReady) {
      return;
    }

    const frameId = requestAnimationFrame((): void => {
      void SplashScreen.hideAsync();
    });

    return (): void => {
      cancelAnimationFrame(frameId);
    };
  }, [isInitialHomeReady, isLoading, pathname]);

  if (isLoading) {
    return null;
  }

  return (
    <View style={styles.root}>
      <AppUpdateManager />
      <PushNotificationManager />
      <Stack
        screenOptions={{
          contentStyle: { backgroundColor: "#EEF3ED" },
          headerShown: false,
        }}
      >
        <Stack.Screen name="index" />
        <Stack.Screen name="(tabs)" />
        <Stack.Protected guard={!isAuthenticated}>
          <Stack.Screen name="(auth)" />
        </Stack.Protected>
        <Stack.Screen name="auth/kakao" />
        <Stack.Screen name="identify" />
        <Stack.Screen name="album-upload" />
        <Stack.Screen name="challenges" />
        <Stack.Screen name="catalog/index" />
        <Stack.Screen name="recent-observations" />
        <Stack.Screen name="identification-opinions" />
        <Stack.Screen name="change-password" />
        <Stack.Screen name="forgot-password" />
        <Stack.Screen name="notifications" />
        <Stack.Screen name="species/[scientificName]" />
        <Stack.Screen name="observations/[observationId]" />
        <Stack.Screen name="users/[userId]/index" />
        <Stack.Screen name="users/[userId]/collection" />
        <Stack.Screen name="users/[userId]/identification-opinions" />
      </Stack>
    </View>
  );
}

export default function RootLayout(): React.JSX.Element {
  return (
    <AuthProvider>
      <RegistrationDraftProvider>
        <AppLaunchProvider>
          <RootNavigator />
        </AppLaunchProvider>
      </RegistrationDraftProvider>
    </AuthProvider>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: "#EEF3ED" },
});
