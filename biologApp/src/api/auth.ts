import { ApiError, apiRequest } from "@/api/client";

export interface UserResponse {
  id: number;
  email: string | null;
  nickname: string;
  description: string;
  profilePhotoUrl: string | null;
  joinedAt: string;
  isActivityInvisible: boolean;
}

export interface RefreshFields {
  refreshToken: string;
  expiresInSeconds: number;
  refreshExpiresAt: string;
}

export interface AuthResponse extends RefreshFields {
  accessToken: string;
  tokenType: string;
  user: UserResponse;
}

export type LoginResponse =
  | {
      registrationRequired: true;
      registrationToken: string;
      accessToken: null;
      tokenType: null;
      user: null;
    }
  | {
      registrationRequired: false;
      refreshToken: string;
      expiresInSeconds: number;
      refreshExpiresAt: string;
      registrationToken: null;
      accessToken: string;
      tokenType: string;
      user: UserResponse;
    };

export type GoogleLoginResponse = LoginResponse;
export type AppleLoginResponse = LoginResponse;
export type NaverLoginResponse = LoginResponse;
export type KakaoLoginResponse = LoginResponse;

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}

function isUserResponse(value: unknown): value is UserResponse {
  return (
    isRecord(value) &&
    typeof value.id === "number" &&
    (typeof value.email === "string" || value.email === null) &&
    typeof value.nickname === "string" &&
    typeof value.description === "string" &&
    (typeof value.profilePhotoUrl === "string" || value.profilePhotoUrl === null) &&
    typeof value.joinedAt === "string" &&
    typeof value.isActivityInvisible === "boolean"
  );
}

function invalidResponse(message: string): ApiError {
  return new ApiError(message, undefined, "invalid-response");
}

export function parseUserResponse(value: unknown): UserResponse {
  if (!isUserResponse(value)) {
    throw invalidResponse("사용자 정보를 불러오지 못했어요. 다시 시도해주세요.");
  }
  return value;
}

function parseAuthResponse(value: unknown): AuthResponse {
  if (
    !isRecord(value) ||
    typeof value.accessToken !== "string" ||
    value.accessToken.length === 0 ||
    typeof value.tokenType !== "string" ||
    !isUserResponse(value.user)
  ) {
    throw invalidResponse("로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }
  return {
    accessToken: value.accessToken,
    tokenType: value.tokenType,
    user: value.user,
    ...parseRefreshFields(value),
  };
}

function parseRefreshFields(value: Record<string, unknown>): RefreshFields {
  if (typeof value.refreshToken !== "string" || value.refreshToken.length === 0
    || typeof value.expiresInSeconds !== "number" || !Number.isFinite(value.expiresInSeconds) || value.expiresInSeconds <= 0
    || typeof value.refreshExpiresAt !== "string" || !Number.isFinite(Date.parse(value.refreshExpiresAt))) {
    throw invalidResponse("로그인을 완료하지 못했어요. 다시 로그인해주세요.");
  }
  return { refreshToken: value.refreshToken, expiresInSeconds: value.expiresInSeconds, refreshExpiresAt: value.refreshExpiresAt };
}

export async function refreshSession(refreshToken: string): Promise<AuthResponse> {
  const response: unknown = await post<unknown>("/api/auth/refresh", { refreshToken }, "로그인 갱신");
  const parsed: AuthResponse = parseAuthResponse(response);
  return parsed;
}

export async function revokeSession(refreshToken: string): Promise<void> {
  await post<void>("/api/auth/logout", { refreshToken }, "로그아웃");
}

function parseEmailVerificationResponse(
  value: unknown,
): { expiresInSeconds: number } {
  if (
    !isRecord(value) ||
    typeof value.expiresInSeconds !== "number" ||
    !Number.isFinite(value.expiresInSeconds) ||
    value.expiresInSeconds <= 0
  ) {
    throw invalidResponse("인증 코드를 보내지 못했어요. 다시 시도해주세요.");
  }
  return { expiresInSeconds: value.expiresInSeconds };
}

function parseEmailConfirmationResponse(
  value: unknown,
): { verified: boolean } {
  if (!isRecord(value) || typeof value.verified !== "boolean") {
    throw invalidResponse("이메일 인증을 완료하지 못했어요. 다시 시도해주세요.");
  }
  return { verified: value.verified };
}

function parsePasswordResetConfirmationResponse(
  value: unknown,
): { resetToken: string } {
  if (
    !isRecord(value) ||
    typeof value.resetToken !== "string" ||
    value.resetToken.length === 0
  ) {
    throw invalidResponse("비밀번호 변경을 위한 인증을 완료하지 못했어요. 다시 시도해주세요.");
  }
  return { resetToken: value.resetToken };
}

function parseGoogleLoginResponse(value: unknown): GoogleLoginResponse {
  if (!isRecord(value) || typeof value.registrationRequired !== "boolean") {
    throw invalidResponse("Google 로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }

  if (value.registrationRequired) {
    if (
      typeof value.registrationToken !== "string" ||
      value.registrationToken.length === 0
    ) {
      throw invalidResponse("Google 회원가입을 시작하지 못했어요. 다시 시도해주세요.");
    }
    return {
      registrationRequired: true,
      registrationToken: value.registrationToken,
      accessToken: null,
      tokenType: null,
      user: null,
    };
  }

  if (
    typeof value.accessToken !== "string" ||
    value.accessToken.length === 0 ||
    typeof value.tokenType !== "string" ||
    !isUserResponse(value.user)
  ) {
    throw invalidResponse("Google 로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }
  return {
    registrationRequired: false,
    registrationToken: null,
    accessToken: value.accessToken,
    tokenType: value.tokenType,
    user: value.user,
    ...parseRefreshFields(value),
  };
}

function parseAppleLoginResponse(value: unknown): AppleLoginResponse {
  if (!isRecord(value) || typeof value.registrationRequired !== "boolean") {
    throw invalidResponse("Apple 로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }

  if (value.registrationRequired) {
    if (
      typeof value.registrationToken !== "string" ||
      value.registrationToken.length === 0
    ) {
      throw invalidResponse("Apple 회원가입을 시작하지 못했어요. 다시 시도해주세요.");
    }
    return {
      registrationRequired: true,
      registrationToken: value.registrationToken,
      accessToken: null,
      tokenType: null,
      user: null,
    };
  }

  if (
    typeof value.accessToken !== "string" ||
    value.accessToken.length === 0 ||
    typeof value.tokenType !== "string" ||
    !isUserResponse(value.user)
  ) {
    throw invalidResponse("Apple 로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }
  return {
    registrationRequired: false,
    registrationToken: null,
    accessToken: value.accessToken,
    tokenType: value.tokenType,
    user: value.user,
    ...parseRefreshFields(value),
  };
}

function parseNaverLoginResponse(value: unknown): NaverLoginResponse {
  if (!isRecord(value) || typeof value.registrationRequired !== "boolean") {
    throw invalidResponse("네이버 로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }

  if (value.registrationRequired) {
    if (
      typeof value.registrationToken !== "string" ||
      value.registrationToken.length === 0
    ) {
      throw invalidResponse("네이버 회원가입을 시작하지 못했어요. 다시 시도해주세요.");
    }
    return {
      registrationRequired: true,
      registrationToken: value.registrationToken,
      accessToken: null,
      tokenType: null,
      user: null,
    };
  }

  if (
    typeof value.accessToken !== "string" ||
    value.accessToken.length === 0 ||
    typeof value.tokenType !== "string" ||
    !isUserResponse(value.user)
  ) {
    throw invalidResponse("네이버 로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }
  return {
    registrationRequired: false,
    registrationToken: null,
    accessToken: value.accessToken,
    tokenType: value.tokenType,
    user: value.user,
    ...parseRefreshFields(value),
  };
}

function parseKakaoLoginResponse(value: unknown): KakaoLoginResponse {
  if (!isRecord(value) || typeof value.registrationRequired !== "boolean") {
    throw invalidResponse("카카오 로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }

  if (value.registrationRequired) {
    if (
      typeof value.registrationToken !== "string" ||
      value.registrationToken.length === 0
    ) {
      throw invalidResponse("카카오 회원가입을 시작하지 못했어요. 다시 시도해주세요.");
    }
    return {
      registrationRequired: true,
      registrationToken: value.registrationToken,
      accessToken: null,
      tokenType: null,
      user: null,
    };
  }

  if (
    typeof value.accessToken !== "string" ||
    value.accessToken.length === 0 ||
    typeof value.tokenType !== "string" ||
    !isUserResponse(value.user)
  ) {
    throw invalidResponse("카카오 로그인을 완료하지 못했어요. 다시 시도해주세요.");
  }
  return {
    registrationRequired: false,
    registrationToken: null,
    accessToken: value.accessToken,
    tokenType: value.tokenType,
    user: value.user,
    ...parseRefreshFields(value),
  };
}

function post<T>(path: string, body: unknown, label: string): Promise<T> {
  return apiRequest<T>(path, {
    method: "POST",
    json: body,
    label,
    logResponseBody: false,
  });
}

export async function sendEmailVerification(
  email: string,
): Promise<{ expiresInSeconds: number }> {
  const response = await post<unknown>(
    "/api/auth/email-verifications",
    { email },
    "send-email-verification",
  );
  return parseEmailVerificationResponse(response);
}

export async function confirmEmailVerification(
  email: string,
  code: string,
): Promise<{ verified: boolean }> {
  const response = await post<unknown>(
    "/api/auth/email-verifications/confirm",
    { email, code },
    "confirm-email-verification",
  );
  return parseEmailConfirmationResponse(response);
}

export async function signUp(
  email: string,
  password: string,
  nickname: string,
  description: string,
  acceptedTermIds: number[],
): Promise<AuthResponse> {
  const response = await post<unknown>(
    "/api/auth/signup",
    { email, password, nickname, description, acceptedTermIds },
    "signup",
  );
  return parseAuthResponse(response);
}

export async function login(
  email: string,
  password: string,
): Promise<AuthResponse> {
  const response = await post<unknown>(
    "/api/auth/login",
    { email, password },
    "login",
  );
  return parseAuthResponse(response);
}

export async function sendRecoveryEmailVerification(
  email: string,
): Promise<{ expiresInSeconds: number }> {
  const response = await post<unknown>(
    "/api/auth/recovery-email-verifications",
    { email },
    "send-recovery-email-verification",
  );
  return parseEmailVerificationResponse(response);
}

export async function confirmRecoveryEmailVerification(
  email: string,
  code: string,
): Promise<{ verified: boolean }> {
  const response = await post<unknown>(
    "/api/auth/recovery-email-verifications/confirm",
    { email, code },
    "confirm-recovery-email-verification",
  );
  return parseEmailConfirmationResponse(response);
}

export async function requestPasswordResetCode(
  email: string,
): Promise<{ expiresInSeconds: number }> {
  const response = await post<unknown>(
    "/api/auth/password-resets/code",
    { email },
    "request-password-reset-code",
  );
  return parseEmailVerificationResponse(response);
}

export async function confirmPasswordResetCode(
  email: string,
  code: string,
): Promise<{ resetToken: string }> {
  const response = await post<unknown>(
    "/api/auth/password-resets/code/confirm",
    { email, code },
    "confirm-password-reset-code",
  );
  return parsePasswordResetConfirmationResponse(response);
}

export async function resetPassword(
  resetToken: string,
  newPassword: string,
): Promise<void> {
  await post<void>(
    "/api/auth/password-resets",
    { resetToken, newPassword },
    "reset-password",
  );
}

export async function googleLogin(
  idToken: string,
): Promise<GoogleLoginResponse> {
  const response = await post<unknown>(
    "/api/auth/google",
    { idToken },
    "google-login",
  );
  return parseGoogleLoginResponse(response);
}

export async function completeGoogleRegistration(
  registrationToken: string,
  nickname: string,
  description: string,
  recoveryEmail: string,
  acceptedTermIds: number[],
): Promise<AuthResponse> {
  const response = await post<unknown>(
    "/api/auth/google/complete",
    { registrationToken, nickname, description, recoveryEmail, acceptedTermIds },
    "complete-google-registration",
  );
  return parseAuthResponse(response);
}

export async function completeAppleRegistration(
  registrationToken: string,
  nickname: string,
  description: string,
  recoveryEmail: string,
  acceptedTermIds: number[],
): Promise<AuthResponse> {
  const response = await post<unknown>(
    "/api/auth/apple/complete",
    { registrationToken, nickname, description, recoveryEmail, acceptedTermIds },
    "complete-apple-registration",
  );
  return parseAuthResponse(response);
}

export async function naverLogin(
  accessToken: string,
): Promise<NaverLoginResponse> {
  const response = await post<unknown>(
    "/api/auth/naver",
    { accessToken },
    "naver-login",
  );
  return parseNaverLoginResponse(response);
}

export async function completeNaverRegistration(
  registrationToken: string,
  nickname: string,
  description: string,
  recoveryEmail: string,
  acceptedTermIds: number[],
): Promise<AuthResponse> {
  const response = await post<unknown>(
    "/api/auth/naver/complete",
    { registrationToken, nickname, description, recoveryEmail, acceptedTermIds },
    "complete-naver-registration",
  );
  return parseAuthResponse(response);
}

export async function kakaoLogin(
  ticket: string,
): Promise<KakaoLoginResponse> {
  const response = await post<unknown>(
    "/api/auth/kakao/exchange",
    { ticket },
    "kakao-login-ticket-exchange",
  );
  return parseKakaoLoginResponse(response);
}

export async function completeKakaoRegistration(
  registrationToken: string,
  nickname: string,
  description: string,
  recoveryEmail: string,
  acceptedTermIds: number[],
): Promise<AuthResponse> {
  const response = await post<unknown>(
    "/api/auth/kakao/complete-registration",
    { registrationToken, nickname, description, recoveryEmail, acceptedTermIds },
    "complete-kakao-registration",
  );
  return parseAuthResponse(response);
}

export async function currentUser(
  accessToken: string,
): Promise<UserResponse> {
  const response = await apiRequest<unknown>("/api/auth/me", {
    accessToken,
    label: "current-user",
    logResponseBody: false,
  });
  return parseUserResponse(response);
}

export async function createAppleLoginChallenge(): Promise<string> {
  const response: unknown = await post<unknown>(
    "/api/auth/apple/challenge", {}, "apple-login-challenge",
  );
  if (!isRecord(response) || typeof response.nonce !== "string" || !response.nonce) {
    throw invalidResponse("Apple 인증 요청을 생성하지 못했습니다.");
  }
  return response.nonce;
}

export async function appleLogin(idToken: string, nonce: string, authorizationCode: string): Promise<AppleLoginResponse> {
  const response: unknown = await post<unknown>(
    "/api/auth/apple", { idToken, nonce, authorizationCode }, "apple-login",
  );
  return parseAppleLoginResponse(response);
}
