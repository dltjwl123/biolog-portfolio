import React, { useEffect, useRef, useState, type ReactElement } from "react";
import { publicPost } from "./api";
import policy from "./privacy-policy.html?raw";
import introduction from "./deletion-introduction.html?raw";
import scope from "./deletion-scope.html?raw";

export function PublicPage(): ReactElement {
  const privacy: boolean = location.pathname.startsWith("/privacy-policy");
  const [nickname, setNickname] = useState<string>("");
  const [email, setEmail] = useState<string>("");
  const [code, setCode] = useState<string>("");
  const [consent, setConsent] = useState<boolean>(false);
  const [verified, setVerified] = useState<boolean>(false);
  const [busy, setBusy] = useState<boolean>(false);
  const [message, setMessage] = useState<string>("");
  const locked = useRef<boolean>(false);
  useEffect(() => {
    document.title = privacy ? "초록담 개인정보처리방침" : "초록담 계정 삭제 안내";
    const canonical: HTMLLinkElement = document.createElement("link");
    canonical.rel = "canonical"; canonical.href = "https://example.org/" + (privacy ? "privacy-policy/" : "account-deletion/");
    document.head.append(canonical);
    return (): void => { canonical.remove(); };
  }, [privacy]);
  const reset = (): void => { setVerified(false); setCode(""); setConsent(false); setMessage("계정 정보가 변경되면 인증번호를 다시 받아주세요."); };
  const run = async (submit: boolean): Promise<void> => {
    if (locked.current) return;
    if (nickname.trim().length < 2 || nickname.trim().length > 20 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setMessage("닉네임 2~20자와 올바른 복구 이메일을 입력해주세요."); return;
    }
    if (submit && (!verified || !/^\d{6}$/.test(code.trim()) || !consent)) {
      setMessage("6자리 인증번호와 삭제 동의를 확인해주세요."); return;
    }
    locked.current = true; setBusy(true); setMessage("");
    try {
      const identity = { nickname: nickname.trim(), recoveryEmail: email.trim().toLowerCase() };
      await publicPost(submit ? "/api/account-deletion/requests" : "/api/account-deletion/verifications",
        submit ? { ...identity, verificationCode: code.trim(), agreedToDeletion: true } : identity);
      if (submit) {
        setNickname(""); setEmail(""); setCode(""); setConsent(false); setVerified(false);
        setMessage("계정 접근이 즉시 차단되었으며 관련 데이터 삭제가 시작되었습니다. 삭제는 최대 7일 이내 완료됩니다.");
      } else {
        setVerified(true);
        setMessage("입력한 계정 정보가 확인되면 인증번호를 전송했습니다. 닉네임과 복구 이메일을 확인해주세요.");
      }
    } catch (error: unknown) { setMessage(error instanceof Error ? error.message : "요청에 실패했습니다."); }
    finally { locked.current = false; setBusy(false); }
  };
  return <main className="page-shell">
    <nav className="site-nav" aria-label="법적 고지"><a className="brand" href="/account-deletion/"><img src="/assets/chorokdam-symbol.png" alt="" width="40" height="40"/><span>초록담</span></a>
      <a href={privacy ? "/account-deletion/" : "/privacy-policy/"}>{privacy ? "계정 삭제 요청" : "개인정보처리방침"}</a></nav>
    {privacy ? <div dangerouslySetInnerHTML={{ __html: policy }}/> : <article className="card">
      <div dangerouslySetInnerHTML={{ __html: introduction }}/>
      <section className="section" aria-labelledby="request-form-title"><h2 id="request-form-title">탈퇴 요청</h2>
        <form className="request-form" onSubmit={(event): void => { event.preventDefault(); void run(true); }}>
          <fieldset disabled={busy}><label htmlFor="nickname">현재 닉네임</label><input id="nickname" name="nickname" value={nickname} minLength={2} maxLength={20} required autoComplete="nickname" onChange={(event): void => { setNickname(event.target.value); reset(); }}/>
            <label htmlFor="recoveryEmail">복구 이메일</label><input id="recoveryEmail" name="recoveryEmail" type="email" value={email} required autoComplete="email" onChange={(event): void => { setEmail(event.target.value); reset(); }}/>
            <button type="button" onClick={(): void => { void run(false); }}>{busy ? "처리 중..." : verified ? "인증번호 다시 받기" : "인증번호 받기"}</button>
            {verified && <><label htmlFor="verificationCode">6자리 인증번호</label><input id="verificationCode" name="verificationCode" value={code} inputMode="numeric" maxLength={6} autoComplete="one-time-code" onChange={(event): void => { setCode(event.target.value); }}/>
              <label className="consent"><input type="checkbox" checked={consent} onChange={(event): void => { setConsent(event.target.checked); }}/>계정 및 관련 데이터 삭제에 동의합니다.</label>
              <button type="submit">탈퇴 요청 접수하기</button></>}
          </fieldset><p role="status" aria-live="polite">{message}</p>
        </form>
      </section><div dangerouslySetInnerHTML={{ __html: scope }}/>
    </article>}
  </main>;
}
