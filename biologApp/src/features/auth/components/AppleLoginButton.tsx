import * as AppleAuthentication from "expo-apple-authentication";
import { useEffect, useState } from "react";
import { Platform } from "react-native";

import { SocialLoginButton } from "@/features/auth/components/SocialLoginButton";

type AppleLoginButtonProps = {
  disabled: boolean;
  onPress: () => void | Promise<void>;
};

export function AppleLoginButton({ disabled, onPress }: AppleLoginButtonProps): React.JSX.Element | null {
  const [available, setAvailable] = useState<boolean>(false);

  useEffect((): (() => void) | void => {
    if (Platform.OS !== "ios") {
      return;
    }
    let active: boolean = true;
    void AppleAuthentication.isAvailableAsync().then((value: boolean): void => {
      if (__DEV__) console.info("[Apple Auth] available:", value);
      if (active) setAvailable(value);
    }).catch((error: unknown): void => {
      if (__DEV__) console.info("[Apple Auth] availability check failed:", error);
      if (active) setAvailable(false);
    });
    return (): void => { active = false; };
  }, []);

  if (!available) return null;

  return (
    <SocialLoginButton provider="apple" disabled={disabled} onPress={onPress} />
  );
}
