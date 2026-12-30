import { AuthenticationGuard } from "@/features/auth/components/AuthenticationGuard";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { UserProfileView } from "@/features/profile/components/UserProfileView";

export default function MyProfileRoute(): React.JSX.Element | null {
  const { isAuthenticated, user } = useAuth();

  if (!isAuthenticated || !user) {
    return <AuthenticationGuard returnTo="profile" />;
  }

  return <UserProfileView title="내 정보" userId={user.id} />;
}
