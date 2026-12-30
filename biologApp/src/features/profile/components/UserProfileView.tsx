import * as Application from "expo-application";
import { router, type Href, useFocusEffect } from "expo-router";
import * as Updates from "expo-updates";
import { useCallback, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  Linking,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from "react-native";

import { ApiError, getApiUrl } from "@/api/client";
import {
  fetchUserProfile,
  deactivateUser,
  updateNickname,
  updateUserProfile,
  type UserProfileResponse,
} from "@/api/profile";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { isValidNickname } from "@/features/auth/validation";
import { openLogin } from "@/features/auth/navigation";
import { ProfileReportDialog } from "@/features/moderation/ProfileReportDialog";
import {
  ProfileDescription,
  ProfileEditForm,
} from "@/features/profile/components/ProfileDetails";
import { ProfileDeactivationSection } from "@/features/profile/components/ProfileDeactivationSection";
import { ProfileActivitySection } from "@/features/profile/components/ProfileActivitySection";
import { ProfilePhotoPicker } from "@/features/profile/components/ProfilePhotoPicker";
import {
  ProfilePhotoSelectionError,
  selectProfilePhoto,
} from "@/features/profile/services/selectProfilePhoto";

interface UserProfileViewProps {
  onBack?: () => void;
  title?: string;
  userId: number;
}

const nativeAppVersion: string | null = Application.nativeApplicationVersion;
const manualVersion: string | null = nativeAppVersion?.split(".")[0] ?? null;
const nativeBuildVersion: string | null = Application.nativeBuildVersion;
const updateId: string | null = Updates.isEmbeddedLaunch
  ? null
  : Updates.updateId?.slice(0, 8) ?? null;
const appVersionLabel: string | null = manualVersion && nativeBuildVersion
  ? `${manualVersion}.${nativeBuildVersion}.${updateId ?? "0"}`
  : null;
const PRIVACY_POLICY_URL = "https://example.org/privacy-policy/";

function formatJoinedAt(joinedAt: string): string {
  const [year, month, day] = joinedAt.split("-");
  return `가입 ${year}. ${month}. ${day}.`;
}

export function UserProfileView({
  onBack,
  title = "사용자 정보",
  userId,
}: UserProfileViewProps): React.JSX.Element {
  const {
    accessToken,
    logout,
    updateUser,
    user: authenticatedUser,
  } = useAuth();
  const [remoteProfile, setRemoteProfile] =
    useState<UserProfileResponse | null>(null);
  const [isEditing, setIsEditing] = useState(false);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [isSaving, setIsSaving] = useState(false);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [description, setDescription] = useState("");
  const [nickname, setNickname] = useState("");
  const [isActivityInvisible, setIsActivityInvisible] = useState(false);
  const [selectedPhotoUri, setSelectedPhotoUri] = useState<string | null>(null);
  const [removeProfilePhoto, setRemoveProfilePhoto] = useState(false);
  const [error, setError] = useState("");
  const [isReportVisible, setIsReportVisible] = useState(false);

  const isMyProfile = authenticatedUser?.id === userId;
  const profile: UserProfileResponse | null = isMyProfile
    ? {
        id: authenticatedUser.id,
        nickname: authenticatedUser.nickname,
        description: authenticatedUser.description,
        profilePhotoUrl: authenticatedUser.profilePhotoUrl,
        joinedAt: authenticatedUser.joinedAt,
        isActivityInvisible: authenticatedUser.isActivityInvisible,
        isDeleted: false,
      }
    : remoteProfile?.id === userId
      ? remoteProfile
      : null;

  useFocusEffect(
    useCallback((): (() => void) => {
      if (isMyProfile) {
        setIsRefreshing(false);
        setError("");
        return (): void => {};
      }

      let active = true;
      setIsRefreshing(true);
      setError("");
      void fetchUserProfile(userId)
        .then((freshProfile: UserProfileResponse): void => {
          if (active) {
            setRemoteProfile(freshProfile);
          }
        })
        .catch((refreshError: unknown): void => {
          if (active) {
            setError(
              refreshError instanceof ApiError
                ? refreshError.message
                : "프로필 정보를 불러오지 못했습니다.",
            );
          }
        })
        .finally((): void => {
          if (active) {
            setIsRefreshing(false);
          }
        });

      return (): void => {
        active = false;
      };
    }, [isMyProfile, userId]),
  );

  const canEdit = Boolean(
    isMyProfile && accessToken && profile && !profile.isDeleted,
  );

  const handleSelectPhoto = async (): Promise<void> => {
    setError("");
    try {
      const nextPhotoUri = await selectProfilePhoto();
      if (nextPhotoUri) {
        setSelectedPhotoUri(nextPhotoUri);
        setRemoveProfilePhoto(false);
      }
    } catch (selectionError: unknown) {
      setError(
        selectionError instanceof ProfilePhotoSelectionError
          ? selectionError.message
          : "사진을 불러오지 못했습니다.",
      );
    }
  };

  const handleStartEditing = (): void => {
    if (!canEdit || !profile) {
      return;
    }
    setDescription(profile.description);
    setNickname(profile.nickname);
    setIsActivityInvisible(profile.isActivityInvisible);
    setSelectedPhotoUri(null);
    setRemoveProfilePhoto(false);
    setError("");
    setIsEditing(true);
  };

  const handleCancelEditing = (): void => {
    setDescription(profile?.description ?? "");
    setNickname(profile?.nickname ?? "");
    setIsActivityInvisible(profile?.isActivityInvisible ?? false);
    setSelectedPhotoUri(null);
    setRemoveProfilePhoto(false);
    setError("");
    setIsEditing(false);
  };

  const handleRemovePhoto = (): void => {
    if (isSaving) {
      return;
    }
    setSelectedPhotoUri(null);
    setRemoveProfilePhoto(true);
    setError("");
  };

  const handleSave = async (): Promise<void> => {
    if (!canEdit || !accessToken || !authenticatedUser || isSaving) {
      return;
    }
    setIsSaving(true);
    setError("");
    try {
      const normalizedNickname: string = nickname.trim();
      if (!isValidNickname(normalizedNickname)) {
        throw new ApiError("닉네임은 2~20자로 입력해주세요.");
      }
      let nextAuthenticatedUser = authenticatedUser;
      if (normalizedNickname !== authenticatedUser.nickname) {
        nextAuthenticatedUser = await updateNickname(
          accessToken,
          normalizedNickname,
        );
        await updateUser(nextAuthenticatedUser);
      }
      const updatedProfile = await updateUserProfile(
        accessToken,
        description,
        selectedPhotoUri ?? undefined,
        removeProfilePhoto,
        isActivityInvisible,
      );
      await updateUser(
        {
          ...nextAuthenticatedUser,
          description: updatedProfile.description,
          profilePhotoUrl: updatedProfile.profilePhotoUrl,
          isActivityInvisible: updatedProfile.isActivityInvisible,
        },
      );
      setSelectedPhotoUri(null);
      setRemoveProfilePhoto(false);
      setIsEditing(false);
    } catch (saveError: unknown) {
      setError(
        saveError instanceof ApiError
          ? saveError.message
          : "프로필을 저장하지 못했습니다. 잠시 후 다시 시도해주세요.",
      );
    } finally {
      setIsSaving(false);
    }
  };

  const handleDeactivate = async (confirmationNickname: string): Promise<void> => {
    if (
      !accessToken ||
      !authenticatedUser ||
      confirmationNickname !== authenticatedUser.nickname
    ) {
      throw new ApiError("닉네임이 일치하지 않습니다.");
    }

    await deactivateUser(accessToken, confirmationNickname);
    await logout();
  };

  const handleLogout = async (): Promise<void> => {
    if (isLoggingOut) {
      return;
    }

    setIsLoggingOut(true);
    setError("");
    try {
      await logout();
    } catch {
      setError("로그아웃하지 못했습니다. 잠시 후 다시 시도해주세요.");
      setIsLoggingOut(false);
    }
  };

  const openReport = (): void => {
    if (!accessToken) {
      Alert.alert("로그인이 필요해요", "신고하려면 먼저 로그인해 주세요.", [
        { text: "취소", style: "cancel" },
        { text: "로그인", onPress: () => openLogin() },
      ]);
      return;
    }
    setIsReportVisible(true);
  };

  const remotePhotoSource = profile?.profilePhotoUrl
    ? { uri: getApiUrl(profile.profilePhotoUrl) }
    : undefined;
  const displayedPhotoSource = removeProfilePhoto
    ? undefined
    : selectedPhotoUri
      ? { uri: selectedPhotoUri }
      : remotePhotoSource;

  return (
    <View style={styles.container}>
      <View style={styles.header}>
        {onBack ? (
          <Pressable
            accessibilityLabel="이전 화면으로 돌아가기"
            accessibilityRole="button"
            onPress={onBack}
            style={[styles.headerSide, styles.backButton]}
          >
            <Text style={styles.backButtonText}>‹</Text>
          </Pressable>
        ) : (
          <View style={styles.headerSide} />
        )}
        <Text style={styles.headerTitle}>{title}</Text>
        {canEdit ? (
          <Pressable
            accessibilityRole="button"
            disabled={isSaving}
            onPress={isEditing ? handleCancelEditing : handleStartEditing}
            style={styles.headerSide}
          >
            <Text style={styles.editText}>
              {isEditing ? "취소" : "수정하기"}
            </Text>
          </Pressable>
        ) : profile && !profile.isDeleted ? (
          <Pressable
            accessibilityLabel="프로필 신고"
            accessibilityRole="button"
            onPress={openReport}
            style={styles.headerSide}
          >
            <Text style={styles.reportText}>신고</Text>
          </Pressable>
        ) : (
          <View style={styles.headerSide} />
        )}
      </View>

      <ScrollView
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
      >
        {profile?.isDeleted ? (
          <View accessibilityRole="alert" style={styles.deletedBanner}>
            <Text style={styles.deletedTitle}>탈퇴한 사용자입니다</Text>
            <Text style={styles.deletedDescription}>
              이전에 등록한 프로필 정보입니다.
            </Text>
          </View>
        ) : null}

        {profile ? (
          <>
            <ProfilePhotoPicker
              editable={canEdit && isEditing}
              onRemove={displayedPhotoSource ? handleRemovePhoto : undefined}
              onPress={handleSelectPhoto}
              source={displayedPhotoSource}
              size={132}
            />

            <View style={styles.identity}>
              <Text style={styles.nickname}>{profile.nickname}</Text>
            </View>

            <View style={styles.joinDateRow}>
              <Text style={styles.joinDate}>{formatJoinedAt(profile.joinedAt)}</Text>
            </View>

            {canEdit && isEditing ? (
              <ProfileEditForm
                description={description}
                isActivityInvisible={isActivityInvisible}
                isSaving={isSaving}
                nickname={nickname}
                onChangeDescription={setDescription}
                onChangeNickname={setNickname}
                onActivityVisibilityChange={setIsActivityInvisible}
                onSave={handleSave}
              />
            ) : (
              <>
                <ProfileDescription description={profile.description} />
                <ProfileActivitySection
                  isOwner={isMyProfile}
                  isPrivate={!isMyProfile && profile.isActivityInvisible}
                  userId={profile.id}
                />
              </>
            )}
          </>
        ) : null}

        {error ? <Text style={styles.error}>{error}</Text> : null}
        {isRefreshing ? (
          <ActivityIndicator color="#3C9A5F" style={styles.refreshIndicator} />
        ) : null}
        {canEdit && !isEditing && authenticatedUser ? (
          <View style={styles.accountActions}>
            <View style={styles.legalLinks}>
              <Pressable
                accessibilityRole="link"
                onPress={() => void Linking.openURL(PRIVACY_POLICY_URL)}
              >
                <Text style={styles.legalLinkText}>개인정보처리방침</Text>
              </Pressable>
            </View>
            {authenticatedUser.email ? (
              <Pressable
                accessibilityRole="button"
                disabled={isLoggingOut}
                onPress={() => router.push("/change-password" as Href)}
                style={({ pressed }) => [
                  styles.passwordButton,
                  isLoggingOut ? styles.accountActionDisabled : null,
                  pressed ? styles.accountActionPressed : null,
                ]}
              >
                <Text style={styles.passwordButtonText}>비밀번호 변경</Text>
              </Pressable>
            ) : null}
            <Pressable
              accessibilityRole="button"
              disabled={isLoggingOut}
              onPress={() => void handleLogout()}
              style={({ pressed }) => [
                styles.logoutButton,
                isLoggingOut ? styles.accountActionDisabled : null,
                pressed ? styles.accountActionPressed : null,
              ]}
            >
              <Text style={styles.logoutButtonText}>
                {isLoggingOut ? "로그아웃 중..." : "로그아웃"}
              </Text>
            </Pressable>
            <ProfileDeactivationSection
              nickname={authenticatedUser.nickname}
              onConfirm={handleDeactivate}
            />
          </View>
        ) : null}
        {isMyProfile && appVersionLabel ? (
          <Text
            accessibilityLabel={`앱 버전 ${manualVersion}, 빌드 ${nativeBuildVersion}, ${updateId ? `OTA 업데이트 ${updateId}` : "기본 번들"}`}
            style={styles.appVersion}
          >
            {appVersionLabel}
          </Text>
        ) : null}
      </ScrollView>
      {accessToken ? (
        <ProfileReportDialog
          accessToken={accessToken}
          hasProfilePhoto={Boolean(profile?.profilePhotoUrl)}
          onClose={() => setIsReportVisible(false)}
          userId={userId}
          visible={isReportVisible}
        />
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#F3F6F3" },
  header: {
    height: 56,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    paddingHorizontal: 20,
    backgroundColor: "#FFFFFF",
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: "#DFE7DF",
  },
  headerTitle: { color: "#1E2A20", fontSize: 18, fontWeight: "700" },
  headerSide: {
    width: 72,
    minHeight: 40,
    alignItems: "flex-end",
    justifyContent: "center",
  },
  backButton: { alignItems: "flex-start" },
  backButtonText: { color: "#1E2A20", fontSize: 38, lineHeight: 40 },
  editText: { color: "#3C9A5F", fontSize: 14, fontWeight: "700" },
  reportText: { color: "#A53A32", fontSize: 14, fontWeight: "700" },
  content: { alignItems: "center", paddingHorizontal: 24, paddingVertical: 32 },
  deletedBanner: {
    width: "100%",
    marginBottom: 28,
    paddingHorizontal: 20,
    paddingVertical: 18,
    borderWidth: 1,
    borderColor: "#E4A5A1",
    borderRadius: 14,
    backgroundColor: "#FFF0EF",
  },
  deletedTitle: { color: "#A52A24", fontSize: 22, fontWeight: "800" },
  deletedDescription: { marginTop: 6, color: "#7B4945", fontSize: 14 },
  identity: { alignItems: "center", marginTop: 20 },
  nickname: { color: "#1E2A20", fontSize: 24, fontWeight: "800" },
  joinDateRow: { width: "100%", alignItems: "flex-end", marginTop: 20 },
  joinDate: { color: "#8A948C", fontSize: 12 },
  error: { marginTop: 16, color: "#D92D20", fontSize: 13, textAlign: "center" },
  refreshIndicator: { marginTop: 16 },
  accountActions: {
    width: "100%",
    marginTop: 40,
    gap: 12,
  },
  legalLinks: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "center",
    gap: 8,
    marginBottom: 4,
  },
  legalLinkText: { color: "#496D51", fontSize: 13, textDecorationLine: "underline" },
  logoutButton: {
    width: "100%",
    minHeight: 44,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: 24,
    borderWidth: 1,
    borderColor: "#435B3D",
    borderRadius: 10,
    backgroundColor: "#FFFFFF",
  },
  logoutButtonText: { color: "#435B3D", fontSize: 14, fontWeight: "700" },
  accountActionPressed: { opacity: 0.7 },
  accountActionDisabled: { opacity: 0.45 },
  appVersion: {
    alignSelf: "flex-start",
    marginTop: 32,
    color: "#9AA49C",
    fontSize: 11,
  },
  passwordButton: {
    width: "100%",
    minHeight: 44,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: 24,
    borderRadius: 10,
    backgroundColor: "#435B3D",
  },
  passwordButtonText: { color: "#FFFFFF", fontSize: 14, fontWeight: "700" },
});
