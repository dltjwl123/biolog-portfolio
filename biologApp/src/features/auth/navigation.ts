import { router, type Href } from "expo-router";
import { useCallback } from "react";

import { useAuth } from "@/features/auth/contexts/AuthContext";

export type AuthenticationReturnTo =
  | "challenges"
  | "collection"
  | "identification-opinions"
  | "notifications"
  | "identify"
  | "album-upload"
  | "profile"
  | `observation:${string}`;

type AuthenticationPath =
  | "/login"
  | "/signup"
  | "/signup-email"
  | "/complete-profile";

export function normalizeAuthenticationReturnTo(
  value: string | string[] | undefined,
): AuthenticationReturnTo | undefined {
  const normalized = Array.isArray(value) ? value[0] : value;
  if (
    normalized === "challenges" ||
    normalized === "collection" ||
    normalized === "identification-opinions" ||
    normalized === "notifications" ||
    normalized === "identify" ||
    normalized === "album-upload" ||
    normalized === "profile"
  ) {
    return normalized;
  }
  if (
    normalized &&
    /^observation:[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(
      normalized,
    )
  ) {
    return normalized as `observation:${string}`;
  }
  return undefined;
}

export function authenticationHref(
  pathname: AuthenticationPath,
  returnTo?: AuthenticationReturnTo,
): Href {
  return returnTo
    ? ({ pathname, params: { returnTo } } as Href)
    : (pathname as Href);
}

export function destinationAfterAuthentication(
  returnTo?: AuthenticationReturnTo,
): Href {
  if (returnTo === "challenges") {
    return "/challenges" as Href;
  }
  if (returnTo === "identify") {
    return "/identify" as Href;
  }
  if (returnTo === "album-upload") {
    return "/album-upload" as Href;
  }
  if (returnTo === "collection") {
    return "/collection" as Href;
  }
  if (returnTo === "identification-opinions") {
    return "/identification-opinions" as Href;
  }
  if (returnTo === "notifications") {
    return "/notifications" as Href;
  }
  if (returnTo === "profile") {
    return "/profile" as Href;
  }
  if (returnTo?.startsWith("observation:")) {
    const observationId = returnTo.slice("observation:".length);
    return {
      pathname: "/observations/[observationId]",
      params: { observationId },
    } as Href;
  }
  return "/home" as Href;
}

export function openLogin(returnTo?: AuthenticationReturnTo): void {
  router.push(authenticationHref("/login", returnTo));
}

export function switchToLogin(returnTo?: AuthenticationReturnTo): void {
  router.replace(authenticationHref("/login", returnTo));
}

export function switchToSignup(returnTo?: AuthenticationReturnTo): void {
  router.replace(authenticationHref("/signup", returnTo));
}

export function continueEmailSignup(
  returnTo?: AuthenticationReturnTo,
): void {
  router.push(authenticationHref("/signup-email", returnTo));
}

export function continueProfileCompletion(
  returnTo?: AuthenticationReturnTo,
): void {
  router.push(authenticationHref("/complete-profile", returnTo));
}

export function replaceCallbackWithProfileCompletion(
  returnTo?: AuthenticationReturnTo,
): void {
  router.replace(authenticationHref("/complete-profile", returnTo));
}

export function completeAuthentication(
  returnTo?: AuthenticationReturnTo,
): void {
  router.replace(destinationAfterAuthentication(returnTo));
}

export function cancelAuthentication(): void {
  if (router.canGoBack()) {
    router.back();
    return;
  }
  router.replace("/home");
}

interface AuthenticationNavigation {
  openProtectedRoute: (destination: AuthenticationReturnTo) => void;
}

export function useAuthenticationNavigation(): AuthenticationNavigation {
  const { isAuthenticated } = useAuth();

  const openProtectedRoute = useCallback(
    (destination: AuthenticationReturnTo): void => {
      if (isAuthenticated) {
        router.push(destinationAfterAuthentication(destination));
        return;
      }
      openLogin(destination);
    },
    [isAuthenticated],
  );

  return { openProtectedRoute };
}
