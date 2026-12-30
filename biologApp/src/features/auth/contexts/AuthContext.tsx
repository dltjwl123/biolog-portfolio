import * as SecureStore from "expo-secure-store";
import {
  type PropsWithChildren,
  useCallback,
  createContext,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";

import {
  type AuthResponse,
  type UserResponse,
  currentUser, refreshSession, revokeSession,
} from "@/api/auth";
import { ApiError, setAuthenticationRecovery } from "@/api/client";
import { signOutGoogle } from "@/features/auth/services/googleAuth";
import { signOutNaver } from "@/features/auth/services/naverAuth";
import { unregisterCurrentPushToken } from "@/features/notifications/services/pushTokenRegistration";

const INVALID_SESSION_STATUSES = new Set([401]);
const REFRESH_SESSION_KEY = "biolog.refreshSession";

async function deleteStoredSession(): Promise<boolean> {
  try {
    await SecureStore.deleteItemAsync(REFRESH_SESSION_KEY);
    return true;
  } catch {
    // 일시적인 저장소 오류일 수 있으므로 한 번 더 시도합니다.
  }

  try {
    await SecureStore.deleteItemAsync(REFRESH_SESSION_KEY);
    return true;
  } catch {
    return false;
  }
}

type SessionResponse = Pick<AuthResponse, "accessToken"> & {
  user?: UserResponse;
  refreshToken: string;
};

type AuthState = {
  accessToken: string | null;
  isLoading: boolean;
  isAuthenticated: boolean;
  user: UserResponse | null;
  establishSession: (response: SessionResponse) => Promise<void>;
  invalidateSession: (expectedAccessToken?: string) => Promise<void>;
  logout: () => Promise<void>;
  updateUser: (user: UserResponse) => Promise<void>;
};

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: PropsWithChildren) {
  const [isLoading, setIsLoading] = useState(true);
  const [accessToken, setAccessToken] = useState<string | null>(null);
  const [user, setUser] = useState<UserResponse | null>(null);
  const accessTokenRef = useRef<string | null>(null);
  const refreshTokenRef = useRef<string | null>(null);
  const recentAccessTokensRef = useRef<Set<string>>(new Set<string>());
  const refreshPromiseRef = useRef<Promise<string | null> | null>(null);
  const recoverRef = useRef<((token: string) => Promise<string | null>) | null>(null);
  const pendingSessionTokenRef = useRef<string | null>(null);
  const sessionVersionRef = useRef<number>(0);
  const storedTokenOperationRef = useRef<Promise<void>>(Promise.resolve());

  const enqueueStoredTokenOperation = useCallback(
    <T,>(operation: () => Promise<T>): Promise<T> => {
      const pending: Promise<T> = storedTokenOperationRef.current.then(operation, operation);
      storedTokenOperationRef.current = pending.then((): void => undefined, (): void => undefined);
      return pending;
    },
    [],
  );

  useEffect(() => {
    let active = true;
    const sessionVersion: number = ++sessionVersionRef.current;
    async function discardInvalidStoredSession(): Promise<void> {
      await enqueueStoredTokenOperation(async (): Promise<void> => {
        if (active && sessionVersion === sessionVersionRef.current) await deleteStoredSession();
      });
    }
    async function restoreSession() {
      let storedToken: string | null = null;
      try {
        const storedSession: string | null = await enqueueStoredTokenOperation(
          (): Promise<string | null> => SecureStore.getItemAsync(REFRESH_SESSION_KEY),
        );
        if (!storedSession) return;
        let parsed: unknown;
        try { parsed = JSON.parse(storedSession); }
        catch { await discardInvalidStoredSession(); return; }
        if (typeof parsed !== "object" || parsed === null || !("accessToken" in parsed) || !("refreshToken" in parsed)
          || typeof parsed.accessToken !== "string" || !parsed.accessToken
          || typeof parsed.refreshToken !== "string" || !parsed.refreshToken) {
          await discardInvalidStoredSession();
          return;
        }
        if (!active || sessionVersion !== sessionVersionRef.current) return;
        storedToken = parsed.accessToken;
        refreshTokenRef.current = parsed.refreshToken;
        accessTokenRef.current = storedToken;
        recentAccessTokensRef.current.add(storedToken);
        let restoredUser: UserResponse;
        try { restoredUser = await currentUser(storedToken); }
        catch (error: unknown) {
          if (!(error instanceof ApiError) || error.status !== 401 || !recoverRef.current) throw error;
          const recovered: string | null = await recoverRef.current(storedToken);
          if (!recovered) throw error;
          storedToken = recovered;
          restoredUser = await currentUser(recovered);
        }
        storedToken = accessTokenRef.current ?? storedToken;
        if (active && sessionVersion === sessionVersionRef.current) {
          accessTokenRef.current = storedToken;
          setAccessToken(storedToken);
          setUser(restoredUser);
        }
      } catch (error: unknown) {
        const sessionIsInvalid =
          error instanceof ApiError &&
          error.status !== undefined &&
          INVALID_SESSION_STATUSES.has(error.status);

        if (sessionIsInvalid) {
          await enqueueStoredTokenOperation(async (): Promise<void> => {
            if (active && sessionVersion === sessionVersionRef.current) {
              await deleteStoredSession();
            }
          });
        }
        // 일시적인 장애라면 저장 토큰은 보존하되 인증 성공으로 간주하지 않습니다.
      } finally {
        if (active) {
          setIsLoading(false);
        }
      }
    }

    void restoreSession();

    return () => {
      active = false;
    };
  }, [enqueueStoredTokenOperation]);

  const establishSession = useCallback(
    async (response: SessionResponse): Promise<void> => {
      if (!response.accessToken || !response.refreshToken) throw new Error("로그인 토큰 쌍이 필요합니다.");
      const sessionVersion: number = ++sessionVersionRef.current;
      pendingSessionTokenRef.current = response.accessToken;
      try {
        const authenticatedUser: UserResponse =
          response.user ?? (await currentUser(response.accessToken));
        await enqueueStoredTokenOperation(async (): Promise<void> => {
          if (sessionVersion !== sessionVersionRef.current) {
            return;
          }
          await SecureStore.setItemAsync(REFRESH_SESSION_KEY, JSON.stringify({ accessToken: response.accessToken, refreshToken: response.refreshToken }));
          if (sessionVersion === sessionVersionRef.current) {
            recentAccessTokensRef.current.clear();
            recentAccessTokensRef.current.add(response.accessToken);
            accessTokenRef.current = response.accessToken;
            refreshTokenRef.current = response.refreshToken;
            setAccessToken(response.accessToken);
            setUser(authenticatedUser);
          }
        });
      } finally {
        if (sessionVersion === sessionVersionRef.current) {
          pendingSessionTokenRef.current = null;
        }
      }
    },
    [enqueueStoredTokenOperation],
  );

  const invalidateSession = useCallback(async (expectedAccessToken?: string): Promise<void> => {
    if (expectedAccessToken !== undefined && (
      expectedAccessToken !== accessTokenRef.current
      || (pendingSessionTokenRef.current !== null
        && pendingSessionTokenRef.current !== expectedAccessToken)
    )) {
      return;
    }
    sessionVersionRef.current += 1;
    accessTokenRef.current = null;
    refreshTokenRef.current = null;
    recentAccessTokensRef.current.clear();
    pendingSessionTokenRef.current = null;
    setAccessToken(null);
    setUser(null);
    const tokenDeleted: boolean = await enqueueStoredTokenOperation(deleteStoredSession);
    if (!tokenDeleted) {
      console.error("저장된 로그인 토큰을 삭제하지 못했습니다.");
    }
  }, [enqueueStoredTokenOperation]);

  const recoverSession = useCallback(async (failedToken: string): Promise<string | null> => {
    if (pendingSessionTokenRef.current !== null) return null;
    if (accessTokenRef.current !== failedToken) {
      return recentAccessTokensRef.current.has(failedToken) ? accessTokenRef.current : null;
    }
    if (refreshPromiseRef.current) return refreshPromiseRef.current;
    if (!refreshTokenRef.current) {
      await invalidateSession(failedToken);
      return null;
    }
    const version: number = sessionVersionRef.current;
    const credential: string = refreshTokenRef.current;
    const pending: Promise<string | null> = (async (): Promise<string | null> => {
      try {
        const response: AuthResponse = await refreshSession(credential);
        return await enqueueStoredTokenOperation(async (): Promise<string | null> => {
          if (version !== sessionVersionRef.current) return null;
          await SecureStore.setItemAsync(REFRESH_SESSION_KEY, JSON.stringify({ accessToken: response.accessToken, refreshToken: response.refreshToken }));
          recentAccessTokensRef.current.add(response.accessToken);
          if (recentAccessTokensRef.current.size > 8) {
            const oldest: string | undefined = recentAccessTokensRef.current.values().next().value;
            if (oldest) recentAccessTokensRef.current.delete(oldest);
          }
          accessTokenRef.current = response.accessToken;
          refreshTokenRef.current = response.refreshToken;
          setAccessToken(response.accessToken);
          setUser(response.user);
          return response.accessToken;
        });
      } catch (error: unknown) {
        if (error instanceof ApiError && error.status === 401) {
          await invalidateSession(failedToken);
          return null;
        }
        throw error;
      }
    })();
    refreshPromiseRef.current = pending;
    try { return await pending; }
    finally { if (refreshPromiseRef.current === pending) refreshPromiseRef.current = null; }
  }, [enqueueStoredTokenOperation, invalidateSession]);
  useEffect(() => {
    recoverRef.current = recoverSession;
    return setAuthenticationRecovery(recoverSession);
  }, [recoverSession]);

  const logout = useCallback(async (): Promise<void> => {
    const authenticatedAccessToken: string | null = accessTokenRef.current;
    const refreshToken: string | null = refreshTokenRef.current;
    await invalidateSession();

    await Promise.allSettled([
      ...(refreshToken ? [revokeSession(refreshToken)] : []),
      signOutGoogle(),
      signOutNaver(),
      ...(authenticatedAccessToken
        ? [unregisterCurrentPushToken(authenticatedAccessToken)]
        : []),
    ]);
  }, [invalidateSession]);

  const updateUser = useCallback(
    async (nextUser: UserResponse): Promise<void> => {
      setUser(nextUser);
    },
    [],
  );

  const value = useMemo<AuthState>(
    () => ({
      accessToken,
      isLoading,
      isAuthenticated: accessToken !== null,
      user,
      establishSession,
      invalidateSession,
      logout,
      updateUser,
    }),
    [
      accessToken,
      establishSession,
      invalidateSession,
      isLoading,
      logout,
      updateUser,
      user,
    ],
  );

  return (
    <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("AuthProvider 내부에서 사용해야 합니다.");
  }
  return context;
}
