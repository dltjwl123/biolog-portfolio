import { useCallback, useRef } from "react";

export type ReleaseAuthOperation = () => void;
export type AcquireAuthOperation = () => ReleaseAuthOperation | null;

export function useAuthOperationLock(): AcquireAuthOperation {
  const activeOperationRef = useRef<symbol | null>(null);

  return useCallback((): ReleaseAuthOperation | null => {
    if (activeOperationRef.current !== null) {
      return null;
    }

    const operation = Symbol("auth-operation");
    activeOperationRef.current = operation;

    return (): void => {
      if (activeOperationRef.current === operation) {
        activeOperationRef.current = null;
      }
    };
  }, []);
}
