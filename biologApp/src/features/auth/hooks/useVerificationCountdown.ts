import { useCallback, useEffect, useRef, useState } from "react";
import { AppState, type AppStateStatus } from "react-native";

interface VerificationCountdown {
  remainingSeconds: number;
  setRemainingSeconds: (seconds: number) => void;
  getRemainingSeconds: () => number;
}

export function useVerificationCountdown(): VerificationCountdown {
  const expiresAtRef = useRef<number>(0);
  const [expiresAt, setExpiresAt] = useState<number>(0);
  const [remainingSeconds, updateRemainingSeconds] = useState<number>(0);

  const getRemainingSeconds = useCallback((): number =>
    Math.max(0, Math.ceil((expiresAtRef.current - Date.now()) / 1_000)),
  []);

  const setRemainingSeconds = useCallback((seconds: number): void => {
    const duration: number = Number.isFinite(seconds) ? Math.max(0, seconds) : 0;
    const deadline: number = duration > 0 ? Date.now() + duration * 1_000 : 0;
    expiresAtRef.current = deadline;
    setExpiresAt(deadline);
    updateRemainingSeconds(Math.ceil(duration));
  }, []);

  useEffect((): (() => void) | undefined => {
    if (expiresAt === 0) {
      return undefined;
    }

    let timer: ReturnType<typeof setTimeout> | undefined;
    const refresh = (): void => {
      clearTimeout(timer);
      const seconds: number = getRemainingSeconds();
      updateRemainingSeconds(seconds);
      if (seconds > 0) {
        timer = setTimeout(refresh, 1_000);
      }
    };
    const subscription = AppState.addEventListener(
      "change",
      (state: AppStateStatus): void => {
        if (state === "active") {
          refresh();
        }
      },
    );
    refresh();
    return (): void => {
      clearTimeout(timer);
      subscription.remove();
    };
  }, [expiresAt, getRemainingSeconds]);

  return { remainingSeconds, setRemainingSeconds, getRemainingSeconds };
}
