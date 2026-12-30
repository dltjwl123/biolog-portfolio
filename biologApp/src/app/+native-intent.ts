type SystemPathOptions = {
  path: string;
  initial: boolean;
};

export function redirectSystemPath({ path }: SystemPathOptions): string | null {
  // 네이버 SDK가 성공·취소 콜백을 처리하므로 Router는 화면을 이동하지 않는다.
  if (/^demoportfolioauth:/i.test(path)) {
    return null;
  }

  return path;
}
