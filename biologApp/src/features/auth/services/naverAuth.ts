import NaverLogin from "@react-native-seoul/naver-login";

const NAVER_LOGIN_APP_NAME = "Biolog";
const NAVER_LOGIN_URL_SCHEME = "demoportfolioauth";

let configured = false;

function ensureConfigured(): void {
  if (configured) {
    return;
  }

  const consumerKey = process.env.EXPO_PUBLIC_NAVER_LOGIN_CLIENT_ID?.trim();
  const consumerSecret =
    process.env.EXPO_PUBLIC_NAVER_LOGIN_CLIENT_SECRET?.trim();
  if (!consumerKey || !consumerSecret) {
    throw new Error("네이버 로그인에 실패했습니다. 잠시 후 다시 시도해주세요.");
  }

  NaverLogin.initialize({
    appName: NAVER_LOGIN_APP_NAME,
    consumerKey,
    consumerSecret,
    serviceUrlSchemeIOS: NAVER_LOGIN_URL_SCHEME,
  });
  configured = true;
}

export async function requestNaverAccessToken(): Promise<string | null> {
  ensureConfigured();
  const response = await NaverLogin.login();

  if (response.isSuccess && response.successResponse?.accessToken) {
    return response.successResponse.accessToken;
  }
  if (response.failureResponse?.isCancel) {
    return null;
  }
  throw new Error("네이버 인증을 완료하지 못했습니다.");
}

export async function signOutNaver(): Promise<void> {
  if (configured) {
    await NaverLogin.logout();
  }
}
