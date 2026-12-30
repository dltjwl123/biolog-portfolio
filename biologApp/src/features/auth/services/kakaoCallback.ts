export class KakaoCallbackError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "KakaoCallbackError";
  }
}

function singleQueryParameter(
  value: string | null,
): string | null {
  return value && value.length > 0 ? value : null;
}

export function parseKakaoCallback(url: string): string | null {
  let parsedUrl: URL;
  try {
    parsedUrl = new URL(url);
  } catch {
    throw new KakaoCallbackError("카카오 로그인에 실패했습니다. 다시 시도해주세요.");
  }

  if (
    parsedUrl.protocol !== "biologdemo:" ||
    parsedUrl.hostname !== "auth" ||
    parsedUrl.pathname !== "/kakao"
  ) {
    throw new KakaoCallbackError("카카오 로그인에 실패했습니다. 다시 시도해주세요.");
  }

  const error = singleQueryParameter(parsedUrl.searchParams.get("error"));
  if (error === "authorization_failed") {
    return null;
  }
  if (error) {
    throw new KakaoCallbackError("카카오 인증 결과를 확인할 수 없습니다.");
  }

  const tickets = parsedUrl.searchParams.getAll("ticket");
  if (tickets.length !== 1 || tickets[0].length === 0) {
    throw new KakaoCallbackError("카카오 로그인에 실패했습니다. 다시 시도해주세요.");
  }
  return tickets[0];
}
