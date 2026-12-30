import { fetch as expoFetch } from "expo/fetch";

type FetchInput = Parameters<typeof expoFetch>[0];
type FetchOptions = Parameters<typeof expoFetch>[1];
type RequiredFetchOptions = NonNullable<FetchOptions>;
type FetchResponse = Awaited<ReturnType<typeof expoFetch>>;

const MAX_LOGGED_RESPONSE_LENGTH = 10_000;
const DEFAULT_TIMEOUT_MS = 15_000;
const SENSITIVE_KEY_PATTERN = /authorization|api[-_]?key|password|secret|token|ticket|code|email|latitude|longitude|location|nickname|description|photo|url/i;

type AuthenticationRecovery = (failedAccessToken: string) => Promise<string | null>;
let authenticationRecovery: AuthenticationRecovery | null = null;
export function setAuthenticationRecovery(handler: AuthenticationRecovery): () => void {
  authenticationRecovery = handler;
  return (): void => { if (authenticationRecovery === handler) authenticationRecovery = null; };
}

export type ApiErrorKind =
  | "configuration"
  | "http"
  | "invalid-response"
  | "network"
  | "timeout";

export class ApiError extends Error {
  constructor(
    message: string,
    readonly status?: number,
    readonly kind: ApiErrorKind = "http",
  ) {
    super(message);
    this.name = "ApiError";
  }
}

export type ApiErrorMessageOverrides = Readonly<
  Partial<Record<number, string>>
>;

// Only reviewed messages may cross the server-to-screen boundary.
const PUBLIC_SERVER_MESSAGES: ReadonlyMap<string, string> = new Map([
  ...[
    "이미 사용 중인 닉네임입니다.",
    "닉네임은 2자 이상 20자 이하로 입력해주세요.",
    "이미 사용 중인 이메일입니다.",
    "이미 사용 중인 이메일이거나 닉네임입니다.",
    "이메일 또는 비밀번호가 올바르지 않습니다.",
    "현재 비밀번호가 올바르지 않습니다.",
    "새 비밀번호는 현재 비밀번호와 다르게 입력해주세요.",
    "이메일 회원만 비밀번호를 변경할 수 있습니다.",
    "인증 코드가 올바르지 않거나 만료되었습니다.",
    "인증 코드가 올바르지 않습니다.",
    "인증 코드를 먼저 요청해주세요.",
    "인증 코드를 다시 요청해주세요.",
    "인증 시간이 만료되었습니다. 코드를 다시 요청해주세요.",
    "이메일 인증을 완료해주세요.",
    "비밀번호 재설정 인증이 만료되었습니다. 다시 시도해주세요.",
    "로그인이 만료되었습니다. 다시 로그인해주세요.",
    "이용이 제한된 계정입니다.",
    "탈퇴한 사용자입니다.",
    "비공개 활동 내역입니다.",
  ].map((message: string): [string, string] => [message, message]),
  ["오늘 사용할 수 있는 식물 동정 요청을 모두 사용했습니다.", "오늘 사용할 수 있는 식물 이름 찾기 횟수를 모두 사용했어요."],
  ["사진에서 식물을 식별하지 못했습니다.", "사진에서 식물을 찾지 못했어요. 다른 사진으로 다시 시도해주세요."],
  ["동정 결과가 만료되었거나 유효하지 않습니다.", "이름 찾기 결과가 만료되었어요. 식물 이름을 다시 찾아주세요."],
  ["비밀번호는 UTF-8 기준 64바이트 이하로 입력해주세요.", "비밀번호가 너무 길어요. 더 짧게 입력해주세요."],
  ...["Google", "Apple", "네이버", "카카오"].flatMap((provider: string): [string, string][] => [
    [`이미 가입된 ${provider} 계정입니다.`, `이미 가입된 ${provider} 계정입니다.`],
    [`이미 가입된 ${provider} 계정이거나 사용 중인 닉네임입니다.`, `이미 가입된 ${provider} 계정이거나 사용 중인 닉네임입니다.`],
    [`유효하지 않거나 만료된 ${provider} 가입 토큰입니다.`, "가입 시간이 만료되었어요. 회원가입을 다시 시작해주세요."],
  ]),
]);

function getHttpErrorMessage(status: number): string {
  switch (status) {
    case 400: return "입력한 내용을 확인하고 다시 시도해주세요.";
    case 401: return "로그인이 필요해요. 다시 로그인해주세요.";
    case 403: return "이 작업을 할 수 없어요. 접근 권한을 확인해주세요.";
    case 404: return "요청한 정보를 찾을 수 없어요.";
    case 409: return "정보가 변경되었거나 이미 사용 중이에요. 다시 확인해주세요.";
    case 410: return "삭제되었거나 더 이상 사용할 수 없는 정보예요.";
    case 413: return "사진 용량이 너무 커요. 더 작은 사진을 선택해주세요.";
    case 415: return "지원하지 않는 파일 형식이에요. 다른 사진을 선택해주세요.";
    case 422: return "처리하지 못했어요. 입력한 내용이나 사진을 확인해주세요.";
    case 429: return "잠시 후 다시 시도해주세요. 사용할 수 있는 횟수를 초과했어요.";
    default: return "요청을 처리하지 못했어요. 잠시 후 다시 시도해주세요.";
  }
}

export function getApiErrorMessage(
  error: unknown,
  fallbackMessage: string,
  overrides: ApiErrorMessageOverrides = {},
): string {
  if (!(error instanceof ApiError)) {
    return fallbackMessage;
  }
  if (error.kind === "configuration" || error.kind === "invalid-response") {
    return fallbackMessage;
  }
  if (error.status !== undefined) {
    const overrideMessage: string | undefined = overrides[error.status];
    if (overrideMessage) {
      return overrideMessage;
    }
  }
  return error.message;
}

export interface ApiRequestOptions {
  retryAuthentication?: boolean;
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  accessToken?: string;
  headers?: RequiredFetchOptions["headers"];
  body?: RequiredFetchOptions["body"];
  json?: unknown;
  timeoutMs?: number;
  label?: string;
  metadata?: Readonly<Record<string, unknown>>;
  logResponseBody?: boolean;
}

export interface HttpLogOptions {
  label?: string;
  metadata?: Readonly<Record<string, unknown>>;
  logResponseBody?: boolean;
}

let nextRequestId = 1;

function isLoggingEnabled(): boolean {
  return __DEV__ || process.env.EXPO_PUBLIC_HTTP_LOG_ENABLED === "true";
}

function sanitizeUrl(input: FetchInput): string {
  const rawUrl = String(input);

  try {
    const url = new URL(rawUrl);
    return `${url.origin}${url.pathname}`;
  } catch {
    return rawUrl.split("?")[0];
  }
}

function redactSensitiveFields(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(redactSensitiveFields);
  }

  if (value === null || typeof value !== "object") {
    return value;
  }

  return Object.fromEntries(
    Object.entries(value as Record<string, unknown>).map(([key, child]) => [
      key,
      SENSITIVE_KEY_PATTERN.test(key)
        ? "[REDACTED]"
        : redactSensitiveFields(child),
    ]),
  );
}

async function logJsonResponseBody(
  requestId: number,
  response: FetchResponse,
): Promise<void> {
  const contentType = response.headers.get("content-type")?.toLowerCase();
  if (
    !contentType?.includes("application/json") &&
    !contentType?.includes("+json")
  ) {
    return;
  }

  try {
    const body = redactSensitiveFields(await response.json());
    const serializedBody = JSON.stringify(body);

    console.log(
      `[HTTP #${requestId}] body`,
      serializedBody.length > MAX_LOGGED_RESPONSE_LENGTH
        ? `${serializedBody.slice(0, MAX_LOGGED_RESPONSE_LENGTH)}…`
        : body,
    );
  } catch (error: unknown) {
    console.log(
      `[HTTP #${requestId}] body 읽기 실패`,
      error instanceof Error ? error.name : "UnknownError",
    );
  }
}

async function httpFetch(
  input: FetchInput,
  options?: FetchOptions,
  logOptions?: HttpLogOptions,
): Promise<FetchResponse> {
  if (!isLoggingEnabled()) {
    return expoFetch(input, options);
  }

  const requestId = nextRequestId++;
  const method = options?.method ?? "GET";
  const url = sanitizeUrl(input);
  const startedAt = Date.now();
  const label = logOptions?.label ? ` ${logOptions.label}` : "";

  console.log(
    `[HTTP #${requestId}] → ${method} ${url}${label}`,
    redactSensitiveFields(logOptions?.metadata ?? ""),
  );

  try {
    const response = await expoFetch(input, options);
    console.log(
      `[HTTP #${requestId}] ← ${response.status} (${Date.now() - startedAt}ms)`,
    );

    if (logOptions?.logResponseBody === true) {
      void logJsonResponseBody(requestId, response.clone());
    }

    return response;
  } catch (error: unknown) {
    console.log(
      `[HTTP #${requestId}] × ${method} ${url} (${Date.now() - startedAt}ms)`,
      error instanceof Error
        ? { name: error.name }
        : "UnknownError",
    );
    throw error;
  }
}

function getApiBaseUrl(): string {
  const baseUrl = process.env.EXPO_PUBLIC_API_BASE_URL?.trim().replace(/\/$/, "");
  if (!baseUrl) {
    throw new ApiError(
      "서비스에 연결하지 못했어요. 잠시 후 다시 시도해주세요.",
      undefined,
      "configuration",
    );
  }
  return baseUrl;
}

export function getApiUrl(path: string): string {
  if (/^https?:\/\//i.test(path)) {
    return path;
  }
  if (!path.startsWith("/")) {
    throw new ApiError(
      "요청을 처리하지 못했어요. 잠시 후 다시 시도해주세요.",
      undefined,
      "configuration",
    );
  }
  return `${getApiBaseUrl()}${path}`;
}

async function parseApiError(response: FetchResponse): Promise<ApiError> {
  const body = (await response.json().catch(() => null)) as Record<string, unknown> | null;
  const message: string | undefined = response.status < 500
    ? [body?.detail, body?.message].flatMap((value: unknown): string[] => {
        if (typeof value !== "string") return [];
        const reviewed: string | undefined = PUBLIC_SERVER_MESSAGES.get(value);
        return reviewed ? [reviewed] : [];
      })[0]
    : undefined;
  return new ApiError(message ?? getHttpErrorMessage(response.status), response.status);
}

export async function apiRequest<T>(
  path: string,
  options: ApiRequestOptions = {},
): Promise<T> {
  const abortController = new AbortController();
  const timeout = setTimeout(
    () => abortController.abort(),
    options.timeoutMs ?? DEFAULT_TIMEOUT_MS,
  );
  let requestPrepared: boolean = false;
  try {
    const headers: Headers = new Headers(options.headers);
    if (options.accessToken) {
      headers.set("Authorization", `Bearer ${options.accessToken}`);
    }

    let body: RequiredFetchOptions["body"] = options.body;
    if (options.json !== undefined) {
      headers.set("Content-Type", "application/json");
      body = JSON.stringify(options.json);
    }

    const url: string = getApiUrl(path);
    requestPrepared = true;
    const response = await httpFetch(
      url,
      {
        method: options.method ?? "GET",
        headers,
        body,
        signal: abortController.signal,
      },
      {
        label: options.label,
        metadata: options.metadata,
        logResponseBody: options.logResponseBody,
      },
    );

    if (response.status === 401 && options.accessToken && options.retryAuthentication !== false && authenticationRecovery) {
      clearTimeout(timeout);
      const replacement: string | null = await authenticationRecovery(options.accessToken);
      if (replacement) {
        return await apiRequest<T>(path, { ...options, accessToken: replacement, retryAuthentication: false });
      }
    }
    if (!response.ok) {
      throw await parseApiError(response);
    }
    if (response.status === 204) {
      return undefined as T;
    }
    try {
      return (await response.json()) as T;
    } catch {
      throw new ApiError(
        "정보를 불러오지 못했어요. 잠시 후 다시 시도해주세요.",
        response.status,
        "invalid-response",
      );
    }
  } catch (error: unknown) {
    if (error instanceof ApiError && !abortController.signal.aborted) {
      throw error;
    }
    if (!requestPrepared) {
      throw new ApiError(
        "요청을 처리하지 못했어요. 잠시 후 다시 시도해주세요.",
        undefined,
        "configuration",
      );
    }
    if (
      abortController.signal.aborted ||
      (error instanceof Error && error.name === "AbortError")
    ) {
      throw new ApiError(
        "요청 시간이 초과되었습니다. 다시 시도해주세요.",
        undefined,
        "timeout",
      );
    }
    throw new ApiError(
      "서버에 연결할 수 없습니다. 네트워크 상태를 확인해주세요.",
      undefined,
      "network",
    );
  } finally {
    clearTimeout(timeout);
  }
}
