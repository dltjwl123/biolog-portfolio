export class ApiError extends Error {
  constructor(message: string, readonly status: number) { super(message); }
}
export function apiBase(): string {
  const value: string | undefined = window.BIOLOG_SITE_CONFIG?.apiBaseUrl?.trim().replace(/\/$/, "");
  if (!value) throw new Error("API 설정을 확인해주세요.");
  return value;
}
async function request<T>(path: string, body?: unknown, administrator: boolean = false): Promise<T> {
  const controller: AbortController = new AbortController();
  const timeout: ReturnType<typeof setTimeout> = setTimeout(() => controller.abort(), 15000);
  try {
    const response: Response = await fetch(apiBase() + path, {
      method: body === undefined ? "GET" : "POST", credentials: administrator ? "include" : "omit",
      headers: { ...(body === undefined ? {} : { "Content-Type": "application/json" }),
        ...(administrator ? { "X-Admin-Request": "true" } : {}) },
      ...(body === undefined ? {} : { body: JSON.stringify(body) }), signal: controller.signal,
    });
    if (!response.ok) {
      const problem: { detail?: string } = await response.json().catch(() => ({})) as { detail?: string };
      throw new ApiError(problem.detail ?? (response.status === 401 ? "다시 로그인해주세요." : "요청에 실패했습니다."), response.status);
    }
    return response.status === 204 ? undefined as T : await response.json() as T;
  } catch (error: unknown) {
    if (controller.signal.aborted) throw new Error("요청 시간이 초과되었습니다. 다시 시도해주세요.");
    if (error instanceof ApiError) throw error;
    throw new Error("서버에 연결할 수 없습니다. 잠시 후 다시 시도해주세요.");
  } finally { clearTimeout(timeout); }
}
export function publicPost<T>(path: string, body: unknown): Promise<T> { return request<T>(path, body); }
let refreshing: Promise<void> | null = null;
async function refreshAdmin(): Promise<void> {
  if (refreshing) return refreshing;
  const rotate = async (): Promise<void> => {
    try { await request("/api/admin/auth/me", undefined, true); return; }
    catch (error: unknown) { if (!(error instanceof ApiError) || error.status !== 401) throw error; }
    await request("/api/admin/auth/refresh", {}, true);
  };
  const pending: Promise<void> = navigator.locks
    ? navigator.locks.request("biolog-admin-refresh", rotate) : rotate();
  refreshing = pending;
  try { await pending; } finally { if (refreshing === pending) refreshing = null; }
}
export async function adminApi<T>(path: string, body?: unknown): Promise<T> {
  try { return await request<T>(path, body, true); }
  catch (error: unknown) {
    if (!(error instanceof ApiError) || error.status !== 401 || /\/auth\/(code|login|refresh|logout)$/.test(path)) throw error;
    await refreshAdmin();
    return await request<T>(path, body, true);
  }
}
