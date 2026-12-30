import { ProtectedRouteRedirect } from "@/features/auth/components/AuthenticationGuard";

function Capture(): React.JSX.Element {
  return <ProtectedRouteRedirect returnTo="identify" />;
}

export default Capture;
