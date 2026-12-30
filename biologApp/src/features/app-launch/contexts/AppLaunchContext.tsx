import {
  createContext,
  type PropsWithChildren,
  useCallback,
  useContext,
  useMemo,
  useState,
} from "react";

interface AppLaunchContextValue {
  isInitialHomeReady: boolean;
  markInitialHomeReady: () => void;
}

const AppLaunchContext = createContext<AppLaunchContextValue | null>(null);

export function AppLaunchProvider({
  children,
}: PropsWithChildren): React.JSX.Element {
  const [isInitialHomeReady, setIsInitialHomeReady] =
    useState<boolean>(false);
  const markInitialHomeReady = useCallback((): void => {
    setIsInitialHomeReady(true);
  }, []);
  const value = useMemo<AppLaunchContextValue>(
    () => ({ isInitialHomeReady, markInitialHomeReady }),
    [isInitialHomeReady, markInitialHomeReady],
  );

  return (
    <AppLaunchContext.Provider value={value}>
      {children}
    </AppLaunchContext.Provider>
  );
}

export function useAppLaunch(): AppLaunchContextValue {
  const context = useContext(AppLaunchContext);
  if (!context) {
    throw new Error("useAppLaunch must be used within an AppLaunchProvider");
  }
  return context;
}
