import { Redirect } from "expo-router";

import { useAuth } from "@/features/auth/contexts/AuthContext";
import {
  authenticationHref,
  destinationAfterAuthentication,
  type AuthenticationReturnTo,
} from "@/features/auth/navigation";

interface AuthenticationGuardProps {
  returnTo: AuthenticationReturnTo;
}

export function ProtectedRouteRedirect({
  returnTo,
}: AuthenticationGuardProps): React.JSX.Element {
  const { isAuthenticated } = useAuth();
  const href = isAuthenticated
    ? destinationAfterAuthentication(returnTo)
    : authenticationHref("/login", returnTo);

  return <Redirect href={href} />;
}

export function AuthenticationGuard({
  returnTo,
}: AuthenticationGuardProps): React.JSX.Element {
  return <Redirect href={authenticationHref("/login", returnTo)} />;
}
