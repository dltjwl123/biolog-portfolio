import { uploadPhotos } from "@/api/imageUploads";

import { parseUserResponse, type UserResponse } from "@/api/auth";
import { ApiError, apiRequest } from "@/api/client";

const PROFILE_UPDATE_TIMEOUT_MS = 30_000;

export interface UserProfileResponse {
  id: number;
  nickname: string;
  description: string;
  profilePhotoUrl: string | null;
  joinedAt: string;
  isActivityInvisible: boolean;
  isDeleted: boolean;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}

function parseUserProfileResponse(
  value: unknown,
  missingIsDeletedFallback?: boolean,
): UserProfileResponse {
  const isDeleted =
    isRecord(value) && value.isDeleted === undefined
      ? missingIsDeletedFallback
      : isRecord(value)
        ? value.isDeleted
        : undefined;

  if (
    !isRecord(value) ||
    typeof value.id !== "number" ||
    typeof value.nickname !== "string" ||
    typeof value.description !== "string" ||
    (typeof value.profilePhotoUrl !== "string" &&
      value.profilePhotoUrl !== null) ||
    typeof value.joinedAt !== "string" ||
    typeof value.isActivityInvisible !== "boolean" ||
    typeof isDeleted !== "boolean"
  ) {
    throw new ApiError(
      "프로필을 불러오지 못했어요. 다시 시도해주세요.",
      undefined,
      "invalid-response",
    );
  }
  return {
    id: value.id,
    nickname: value.nickname,
    description: value.description,
    profilePhotoUrl: value.profilePhotoUrl,
    joinedAt: value.joinedAt,
    isActivityInvisible: value.isActivityInvisible,
    isDeleted,
  };
}

export async function fetchUserProfile(
  userId: number,
): Promise<UserProfileResponse> {
  const response = await apiRequest<unknown>(`/api/users/${userId}`, {
    label: "fetch-user-profile",
    metadata: { userId },
    logResponseBody: false,
  });
  return parseUserProfileResponse(response);
}

export async function updateUserProfile(
  accessToken: string,
  description: string,
  profilePhotoUri?: string,
  removeProfilePhoto = false,
  isActivityInvisible = false,
): Promise<UserProfileResponse> {
  if (profilePhotoUri && removeProfilePhoto) throw new ApiError("사진 선택과 삭제를 동시에 요청할 수 없습니다.");
  const uploadSessionId: string | undefined = profilePhotoUri
    ? await uploadPhotos(accessToken, "PROFILE", [profilePhotoUri]) : undefined;

  const response = await apiRequest<unknown>("/api/users/me/profile", {
    method: "PATCH",
    accessToken,
    json: { description, isActivityInvisible, removeProfilePhoto, uploadSessionId },
    timeoutMs: PROFILE_UPDATE_TIMEOUT_MS,
    label: "update-user-profile",
    logResponseBody: false,
  });
  return parseUserProfileResponse(response, false);
}

export async function updateNickname(
  accessToken: string,
  nickname: string,
): Promise<UserResponse> {
  const response = await apiRequest<unknown>("/api/users/me/nickname", {
    method: "PATCH",
    accessToken,
    json: { nickname },
    label: "update-user-nickname",
    logResponseBody: false,
  });
  return parseUserResponse(response);
}

export async function deactivateUser(
  accessToken: string,
  nickname: string,
): Promise<void> {
  await apiRequest<void>("/api/users/me", {
    method: "DELETE",
    accessToken,
    json: { nickname },
    label: "deactivate-user",
    logResponseBody: false,
  });
}

export async function changePassword(
  accessToken: string,
  currentPassword: string,
  newPassword: string,
): Promise<void> {
  await apiRequest<void>("/api/users/me/password", {
    method: "PATCH",
    accessToken,
    json: { currentPassword, newPassword },
    label: "change-user-password",
    logResponseBody: false,
  });
}
