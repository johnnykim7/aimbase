// 서버 왕복 없이 화면을 그리기 전에 판단해야 하므로 토큰의 만료 시각을 브라우저에서 직접 읽는다.
// 서명 검증은 서버 몫이고, 여기서는 로그인 화면으로 보낼지만 정한다.
export function hasLiveAccessToken(): boolean {
  const token = localStorage.getItem("access_token");
  if (!token) return false;
  const payload = token.split(".")[1];
  if (!payload) return false;
  try {
    const { exp } = JSON.parse(atob(payload.replace(/-/g, "+").replace(/_/g, "/")));
    return typeof exp === "number" && exp * 1000 > Date.now();
  } catch {
    return false;
  }
}
