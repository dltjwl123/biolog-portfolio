import React, { useEffect, useRef, useState, type ReactElement } from "react";
import { adminApi, ApiError } from "./api";

interface Admin { id: string; email: string }
interface CaseSummary { caseId: string; targetType: string; status: string; reportCount: number; lastReportedAt: string }
interface Report { reportId: string; reporterId: number | null; reason: string; description: string | null; createdAt: string }
interface Action { actor: string; nextStatus: string; note: string | null; createdAt: string }
interface CaseDetail extends CaseSummary {
  snapshot: Record<string, unknown>; ownerUserId: number | null; imageUrls: string[];
  targetAvailable: boolean; targetChanged: boolean; reports: Report[]; actions: Action[];
}
interface User { id: number; nickname: string | null; blocked: boolean; deleted: boolean; deletionStatus: string | null; blockedUntil: string | null }
interface Sanction { id: string; actor: string; action: string; reason: string | null; createdAt: string; blockedUntil: string | null }
interface Feedback { kind: "pending" | "success" | "error"; text: string }
const errorText = (error: unknown): string => error instanceof Error ? error.message : "요청에 실패했습니다.";
const remaining = (deadline: number, now: number): number => Math.max(0, Math.ceil((deadline - now) / 1000));
const labels: Record<string, string> = {
  OPEN: "미처리", HIDDEN: "비공개", DISMISSED: "기각", DELETED: "삭제", ACTIONED: "조치 완료",
  OBSERVATION: "관찰 기록", IDENTIFICATION_OPINION: "동정 의견", PROFILE_NICKNAME: "닉네임", PROFILE_PHOTO: "프로필 사진",
  BLOCK: "차단", UNBLOCK: "차단 해제", DELETE: "강제 탈퇴", PENDING: "삭제 대기", PROCESSING: "삭제 처리 중", COMPLETED: "삭제 완료",
  SPAM: "스팸", INAPPROPRIATE: "부적절한 내용", HARASSMENT: "괴롭힘", OTHER: "기타",
};
const text = (value: string): string => labels[value] ?? value;
const date = (value: string): string => new Date(value).toLocaleString("ko-KR");

export function AdminPage(): ReactElement {
  const [admin, setAdmin] = useState<Admin | null>(null);
  const [restoring, setRestoring] = useState<boolean>(true);
  const [email, setEmail] = useState<string>("");
  const [code, setCode] = useState<string>("");
  const [view, setView] = useState<"reports" | "users">("reports");
  const [kind, setKind] = useState<"cases" | "profile-cases">("cases");
  const [status, setStatus] = useState<string>("OPEN");
  const [page, setPage] = useState<number>(0);
  const [cases, setCases] = useState<CaseSummary[]>([]);
  const [selected, setSelected] = useState<CaseDetail | null>(null);
  const [users, setUsers] = useState<User[]>([]);
  const [hasNext, setHasNext] = useState<boolean>(false);
  const [searchInput, setSearchInput] = useState<string>("");
  const [search, setSearch] = useState<string>("");
  const [user, setUser] = useState<User | null>(null);
  const [sanctions, setSanctions] = useState<Sanction[]>([]);
  const [reason, setReason] = useState<string>("");
  const [blockPeriod, setBlockPeriod] = useState<string>("1");
  const [customBlockDays, setCustomBlockDays] = useState<string>("");
  const [nicknameConfirmation, setNicknameConfirmation] = useState<string>("");
  const [message, setMessage] = useState<string>("");
  const [busy, setBusy] = useState<boolean>(false);
  const [revision, setRevision] = useState<number>(0);
  const lock = useRef<boolean>(false);
  const [codeExpiresAt, setCodeExpiresAt] = useState<number | null>(null);
  const [cooldowns, setCooldowns] = useState<Record<string, number>>({});
  const [now, setNow] = useState<number>(Date.now());
  const normalizedEmail: string = email.trim().toLowerCase();
  const resendSeconds: number = remaining(cooldowns[normalizedEmail] ?? 0, now);
  const codeSeconds: number = codeExpiresAt === null ? 0 : remaining(codeExpiresAt, now);
  const [feedback, setFeedback] = useState<Feedback | null>(null);
  const [refreshError, setRefreshError] = useState<string>("");
  const [historyState, setHistoryState] = useState<"loading" | "success" | "error">("loading");
  const [historyError, setHistoryError] = useState<string>("");
  const userDetail = useRef<HTMLElement | null>(null);
  const [scrollRevision, setScrollRevision] = useState<number>(0);
  const pendingScroll = useRef<boolean>(false);

  const fail = (error: unknown): void => {
    setMessage(error instanceof Error ? error.message : "요청에 실패했습니다.");
    if (error instanceof ApiError && error.status === 401) { setAdmin(null); setSelected(null); setUser(null); }
  };
  useEffect(() => {
    let active: boolean = true;
    document.title = "초록담 관리자";
    void adminApi<Admin>("/api/admin/auth/me").then((value): void => { if (active) setAdmin(value); })
      .catch((error: unknown): void => { if (active && !(error instanceof ApiError && error.status === 401)) setMessage(error instanceof Error ? error.message : "접속에 실패했습니다."); })
      .finally((): void => { if (active) setRestoring(false); });
    return (): void => { active = false; };
  }, []);
  useEffect(() => {
    if (!admin) return;
    let active: boolean = true;
    const path: string = view === "reports"
      ? `/api/internal/moderation/${kind}?status=${status}&page=${page}&size=30`
      : `/api/admin/users?search=${encodeURIComponent(search)}&page=${page}&size=30`;
    void adminApi<CaseSummary[] | { items: User[]; hasNext: boolean }>(path).then((result): void => {
      if (!active) return;
      if (Array.isArray(result)) { setCases(result); setHasNext(result.length === 30); }
      else { setUsers(result.items); setHasNext(result.hasNext); }
    }).catch((error: unknown): void => { if (active) fail(error); });
    return (): void => { active = false; };
  }, [admin, view, kind, status, page, search, revision]);
  useEffect(() => {
    if (admin || (codeExpiresAt === null && !Object.values(cooldowns).some((deadline: number): boolean => deadline > Date.now()))) return;
    const tick = (): void => { setNow(Date.now()); };
    const timer: ReturnType<typeof setInterval> = setInterval(tick, 1000);
    window.addEventListener("focus", tick);
    document.addEventListener("visibilitychange", tick);
    return (): void => { clearInterval(timer); window.removeEventListener("focus", tick); document.removeEventListener("visibilitychange", tick); };
  }, [admin, codeExpiresAt, cooldowns]);
  useEffect(() => {
    if (view !== "users" || !user || !pendingScroll.current || !userDetail.current) return;
    pendingScroll.current = false;
    userDetail.current.scrollIntoView({ behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "instant" : "smooth", block: "start" });
  }, [view, user, scrollRevision]);

  const perform = async (work: () => Promise<void>): Promise<void> => {
    if (lock.current) return;
    lock.current = true; setBusy(true); setMessage("");
    try { await work(); } catch (error: unknown) { fail(error); }
    finally { lock.current = false; setBusy(false); }
  };
  const selectUser = async (id: number, scroll: boolean = false): Promise<void> => {
    if (scroll) { setUser(null); setFeedback(null); setRefreshError(""); setReason(""); setNicknameConfirmation(""); setBlockPeriod("1"); setCustomBlockDays(""); }
    setSanctions([]); setHistoryState("loading"); setHistoryError("");
    try {
      const result: User = await adminApi<User>(`/api/admin/users/${id}`);
      setUser(result);
      if (scroll) { pendingScroll.current = true; setScrollRevision((value: number): number => value + 1); }
      setSanctions(await adminApi<Sanction[]>(`/api/admin/users/${id}/sanctions`)); setHistoryState("success");
    } catch (error: unknown) {
      setHistoryState("error"); setHistoryError(errorText(error)); throw error;
    }
  };
  const selectCase = (id: string): void => {
    void perform(async (): Promise<void> => {
      setSelected(await adminApi<CaseDetail>(`/api/internal/moderation/${kind}/${id}`)); setReason("");
    });
  };
  const caseAction = (action: string): void => {
    if (!selected || !reason.trim()) { setMessage("처리 사유를 입력해주세요."); return; }
    if (action === "delete" && !window.confirm("비공개 콘텐츠를 삭제하시겠습니까? 관리자 화면에서 복원할 수 없습니다.")) return;
    void perform(async (): Promise<void> => {
      setSelected(await adminApi<CaseDetail>(`/api/internal/moderation/${kind}/${selected.caseId}/${action}`, { note: reason.trim() }));
      setRevision((value: number): number => value + 1); setReason(""); setMessage("처리했습니다.");
    });
  };
  const userAction = (action: "block" | "unblock" | "deletion-requests"): void => {
    if (lock.current || !user) return;
    setRefreshError("");
    if (action !== "unblock" && !reason.trim()) { setFeedback({ kind: "error", text: "제재 사유를 입력해주세요." }); return; }
    const days: number = Number(blockPeriod === "custom" ? customBlockDays : blockPeriod);
    if (action === "block" && (!Number.isInteger(days) || days < 1 || days > 36500)) { setFeedback({ kind: "error", text: "차단 일수는 1 이상 36500 이하의 정수로 입력해주세요." }); return; }
    if (action === "deletion-requests" && nicknameConfirmation.trim() !== user.nickname) { setFeedback({ kind: "error", text: "대상 닉네임을 정확히 입력해주세요." }); return; }
    if (!window.confirm(action === "deletion-requests" ? "계정과 관련 데이터·이미지 삭제를 시작합니다. 이 작업은 되돌릴 수 없습니다. 진행하시겠습니까?" : action === "block" ? `사용자의 로그인을 ${days}일 동안 차단하시겠습니까?` : "사용자의 로그인 차단을 해제하시겠습니까?")) return;
    void perform(async (): Promise<void> => {
      setFeedback({ kind: "pending", text: "제재 요청을 처리 중입니다..." });
      try {
        if (action === "deletion-requests") {
          const result = await adminApi<{ status: string }>(`/api/admin/users/${user.id}/${action}`, { reason: reason.trim(), nickname: nicknameConfirmation.trim() });
          setUser({ ...user, deleted: true, deletionStatus: result.status });
        } else {
          setUser(await adminApi<User>(`/api/admin/users/${user.id}/${action}`, action === "block" ? { reason: reason.trim(), days } : {}));
        }
      } catch (error: unknown) {
        setFeedback({ kind: "error", text: `${errorText(error)}${error instanceof ApiError ? "" : " 처리 결과를 확인할 수 없습니다. 새로고침으로 상태를 확인해주세요."}` });
        if (error instanceof ApiError && error.status === 401) fail(error);
        return;
      }
      setFeedback({ kind: "success", text: action === "block" ? "로그인 차단했습니다." : action === "unblock" ? "로그인 차단을 해제했습니다." : "강제 탈퇴 요청이 접수되었습니다." });
      setReason(""); setNicknameConfirmation("");
      try {
        const results = await Promise.allSettled([
          selectUser(user.id),
          adminApi<{ items: User[]; hasNext: boolean }>(`/api/admin/users?search=${encodeURIComponent(search)}&page=${page}&size=30`),
        ]);
        const list = results[1];
        if (list.status === "fulfilled") { setUsers(list.value.items); setHasNext(list.value.hasNext); }
        for (const result of results) { if (result.status === "rejected") throw result.reason; }
      } catch (error: unknown) {
        setRefreshError(`제재는 처리되었으나 최신 정보 조회에 실패했습니다. ${errorText(error)} 새로고침해주세요.`);
        if (error instanceof ApiError && error.status === 401) fail(error);
      }
    });
  };
  const switchView = (next: "reports" | "users"): void => {
    setView(next); setPage(0); setSelected(null); setUser(null); setReason(""); setMessage(""); setFeedback(null); setRefreshError(""); pendingScroll.current = false;
  };

  if (restoring) return <main className="page-shell"><p role="status">관리자 세션 확인 중...</p></main>;
  if (!admin) return <main className="page-shell"><article className="card"><h1>초록담 관리자 로그인</h1>
    <p>등록된 관리자 이메일로 인증번호를 받아 로그인해주세요. 인증번호는 3분 동안 유효합니다.</p>
    <form onSubmit={(event): void => { event.preventDefault();
      if (codeExpiresAt !== null && remaining(codeExpiresAt, Date.now()) === 0) { setMessage("인증번호가 만료되었습니다. 다시 받아주세요."); return; }
      void perform(async (): Promise<void> => {
      const response = await adminApi<{ admin: Admin }>("/api/admin/auth/login", { email, code });
      setAdmin(response.admin); setCode(""); setCodeExpiresAt(null); setCooldowns({});
    }); }}><fieldset disabled={busy}>
      <label htmlFor="admin-email">관리자 이메일</label><input id="admin-email" type="email" value={email} autoComplete="username" required onChange={(event): void => { setEmail(event.target.value); setCode(""); setCodeExpiresAt(null); setNow(Date.now()); setMessage(""); }}/>
      <button type="button" disabled={!email.trim() || resendSeconds > 0} onClick={(): void => {
        if (remaining(cooldowns[normalizedEmail] ?? 0, Date.now()) > 0) return;
        void perform(async (): Promise<void> => {
        const startedAt: number = Date.now();
        await adminApi("/api/admin/auth/code", { email }); setCode("");
        setCodeExpiresAt(startedAt + 180000); setCooldowns((value: Record<string, number>): Record<string, number> => ({ ...value, [normalizedEmail]: startedAt + 60000 })); setNow(Date.now());
        setMessage("등록된 관리자 이메일이면 인증번호를 발송했습니다. 재전송은 60초 후 가능합니다.");
      }); }}>{resendSeconds > 0 ? `재전송 가능까지 ${resendSeconds}초` : codeExpiresAt === null ? "인증번호 받기" : "인증번호 다시 받기"}</button>
      <div className="admin-code-label"><label htmlFor="admin-code">인증번호</label>{codeExpiresAt !== null && codeSeconds > 0 && <span role="timer" aria-live="off">남은 시간 {String(Math.floor(codeSeconds / 60)).padStart(2, "0")}:{String(codeSeconds % 60).padStart(2, "0")}</span>}</div>
      <input id="admin-code" type="text" inputMode="numeric" pattern="[0-9]{6}" maxLength={6} value={code} autoComplete="one-time-code" required onChange={(event): void => { setCode(event.target.value); }}/>
      {codeExpiresAt !== null && codeSeconds === 0 && <p role="status" className="form-status" data-kind="error">인증번호가 만료되었습니다. 다시 받아주세요.</p>}
      <button type="submit" disabled={codeExpiresAt !== null && codeSeconds === 0}>{busy ? "로그인 중..." : "로그인"}</button>
    </fieldset></form><p role="status">{message}</p><a href="/account-deletion/">공개 사이트로 이동</a>
  </article></main>;

  return <main className="page-shell admin-shell"><header className="site-nav"><a className="brand" href="/admin/">초록담 관리자</a>
    <span>{admin.email}</span><button disabled={busy} onClick={(): void => { void perform(async (): Promise<void> => {
      await adminApi("/api/admin/auth/logout", {}); setAdmin(null); setSelected(null); setUser(null);
    }); }}>로그아웃</button></header>
    <nav className="admin-tabs" aria-label="관리 메뉴"><button aria-pressed={view === "reports"} disabled={busy} onClick={(): void => switchView("reports")}>신고 관리</button>
      <button aria-pressed={view === "users"} disabled={busy} onClick={(): void => switchView("users")}>사용자 관리</button></nav>
    <p role="status" aria-live="polite">{message}</p>
    <section className="card"><h1>{view === "reports" ? "신고 관리" : "사용자 관리"}</h1>
      <fieldset disabled={busy} className="toolbar">{view === "reports" ? <>
        <label>신고 대상<select value={kind} onChange={(event): void => { setKind(event.target.value as "cases" | "profile-cases"); setStatus("OPEN"); setPage(0); setSelected(null); }}><option value="cases">콘텐츠</option><option value="profile-cases">프로필</option></select></label>
        <label>처리 상태<select value={status} onChange={(event): void => { setStatus(event.target.value); setPage(0); setSelected(null); }}>
          {(kind === "cases" ? ["OPEN", "HIDDEN", "DISMISSED", "DELETED"] : ["OPEN", "DISMISSED", "ACTIONED"]).map((value: string): ReactElement => <option key={value} value={value}>{text(value)}</option>)}
        </select></label></> : <form className="admin-search" onSubmit={(event): void => { event.preventDefault(); setSearch(searchInput); setPage(0); }}><label htmlFor="user-search">사용자 ID 또는 닉네임</label><div className="admin-search-row"><input id="user-search" value={searchInput} onChange={(event): void => { setSearchInput(event.target.value); }}/><button type="submit">검색</button></div></form>}
      </fieldset>
      <div className="admin-list-toolbar"><button type="button" disabled={busy} onClick={(): void => { void perform(async (): Promise<void> => {
          setRevision((value: number): number => value + 1); setRefreshError("");
          if (view === "users" && user) await selectUser(user.id);
          if (view === "reports" && selected) setSelected(await adminApi<CaseDetail>(`/api/internal/moderation/${kind}/${selected.caseId}`));
        }); }}>새로고침</button>
      </div>
      <div className="table-scroll"><table><caption>{view === "reports" ? "신고 목록" : "사용자 목록"}</caption><thead><tr>{view === "reports" ? <><th>대상</th><th>상태</th><th>신고 수</th><th>최근 신고</th></> : <><th>ID</th><th>닉네임</th><th>이용 상태</th></>}<th>확인</th></tr></thead>
        <tbody>{view === "reports" ? cases.map((item: CaseSummary): ReactElement => <tr key={item.caseId}><td>{text(item.targetType)}</td><td>{text(item.status)}</td><td>{item.reportCount}</td><td>{date(item.lastReportedAt)}</td><td><button disabled={busy} onClick={(): void => selectCase(item.caseId)}>상세</button></td></tr>)
          : users.map((item: User): ReactElement => <tr key={item.id}><td>{item.id}</td><td>{item.nickname}</td><td>{item.deleted ? "탈퇴 처리 중" : item.blocked ? "차단" : "정상"}</td><td><button disabled={busy} onClick={(): void => { void perform(() => selectUser(item.id, true)); }}>상세</button></td></tr>)}</tbody>
      </table></div>{(view === "reports" ? cases.length : users.length) === 0 && <p>조회 결과가 없습니다.</p>}
      <div className="toolbar"><button disabled={busy || page === 0} onClick={(): void => setPage(page - 1)}>이전</button><span>{page + 1} 페이지</span><button disabled={busy || !hasNext} onClick={(): void => setPage(page + 1)}>다음</button></div>
    </section>
    {view === "reports" && selected && <section className="card"><h2>신고 상세 · {text(selected.targetType)}</h2><p>상태: {text(selected.status)} · 신고 {selected.reportCount}건</p>
      {!selected.targetAvailable && <p className="alert">대상이 삭제되었거나 더 이상 존재하지 않습니다.</p>}{selected.targetChanged && <p className="alert">신고 후 프로필이 변경되었습니다. 현재 항목에 조치할 수 없습니다.</p>}
      <dl>{Object.entries({ 작성자: selected.snapshot.observerNickname ?? selected.snapshot.identifierNickname ?? selected.snapshot.nickname,
        종명: selected.snapshot.speciesName, 설명: selected.snapshot.description, 관찰시각: selected.snapshot.capturedAt }).filter(([, value]): boolean => typeof value === "string").map(([name, value]): ReactElement => <React.Fragment key={name}><dt>{name}</dt><dd>{String(value)}</dd></React.Fragment>)}</dl>
      <div className="report-images">{selected.imageUrls.map((url: string): ReactElement => <a href={url} key={url} target="_blank" rel="noreferrer"><img src={url} alt="신고 대상 이미지" loading="lazy" onError={(event): void => { event.currentTarget.alt = "삭제되었거나 불러올 수 없는 이미지"; }}/></a>)}</div>
      {selected.ownerUserId !== null && <button disabled={busy} onClick={(): void => { const ownerId: number | null = selected.ownerUserId; if (ownerId === null) return; void perform(async (): Promise<void> => { setView("users"); setPage(0); await selectUser(ownerId, true); }); }}>작성자 관리</button>}
      <h3>접수된 신고</h3><ul>{selected.reports.map((report: Report): ReactElement => <li key={report.reportId}>{text(report.reason)} · {date(report.createdAt)}<p>{report.description ?? "추가 설명 없음"}</p></li>)}</ul>
      <fieldset disabled={busy}><label htmlFor="case-reason">처리 사유</label><textarea id="case-reason" value={reason} maxLength={500} onChange={(event): void => { setReason(event.target.value); }}/>
        <div className="toolbar">{selected.status === "OPEN" && <button onClick={(): void => caseAction("dismiss")}>신고 기각</button>}
          {selected.targetAvailable && !selected.targetChanged && (kind === "profile-cases" ? selected.status === "OPEN" && <button onClick={(): void => caseAction("confirm")}>프로필 초기화</button>
            : selected.status === "OPEN" ? <button onClick={(): void => caseAction("hide")}>비공개 처리</button> : selected.status === "HIDDEN" && <><button onClick={(): void => caseAction("restore")}>비공개 해제</button><button className="danger" onClick={(): void => caseAction("delete")}>콘텐츠 삭제</button></>)}
        </div></fieldset><h3>처리 이력</h3><ul>{selected.actions.map((action: Action, index: number): ReactElement => <li key={index}>{text(action.nextStatus)} · {date(action.createdAt)} · {action.actor}<p>{action.note ?? "사유 없음"}</p></li>)}</ul>
    </section>}
    {view === "users" && user && <section className="card admin-user-detail" ref={userDetail}><h2>사용자 상세 · {user.nickname ?? "탈퇴한 사용자"} ({user.id})</h2><p>{user.deleted ? "탈퇴한 계정" : user.blocked ? "로그인 차단됨" : "정상 이용 가능"}</p>
      {user.deletionStatus && <p>데이터 삭제 상태: {text(user.deletionStatus)}</p>}
      {user.blocked && <p>차단 종료: {user.blockedUntil ? date(user.blockedUntil) : "기한 없음"}</p>}
      {!user.deleted && <fieldset disabled={busy}><label htmlFor="user-reason">제재 사유</label><textarea id="user-reason" value={reason} maxLength={500} onChange={(event): void => { setReason(event.target.value); }}/>
        <label htmlFor="block-period">차단 기간</label><select id="block-period" disabled={user.blocked} value={blockPeriod} onChange={(event): void => { setBlockPeriod(event.target.value); }}>
          <option value="1">1일</option><option value="7">7일</option><option value="30">30일</option><option value="custom">직접입력</option>
        </select>
        {blockPeriod === "custom" && <><label htmlFor="custom-block-days">차단 일수 (1~36500일)</label><input id="custom-block-days" type="number" min={1} max={36500} step={1} disabled={user.blocked} value={customBlockDays} onChange={(event): void => { setCustomBlockDays(event.target.value); }}/></>}
        <p>선택한 기간이 지나면 자동으로 차단이 해제됩니다. 차단해제에는 사유 입력이 필요하지 않습니다.</p>
        <div className="toolbar"><button disabled={user.blocked} onClick={(): void => userAction("block")}>로그인 차단</button>
          <button disabled={!user.blocked} onClick={(): void => userAction("unblock")}>차단 해제</button></div>
        <h3>강제 탈퇴</h3><p>계정 접근을 차단하고 관련 데이터·이미지 삭제를 시작합니다. 되돌릴 수 없습니다.</p><label htmlFor="delete-nickname">확인을 위해 대상 닉네임 입력</label><input id="delete-nickname" value={nicknameConfirmation} onChange={(event): void => { setNicknameConfirmation(event.target.value); }}/>
        <button className="danger" onClick={(): void => userAction("deletion-requests")}>강제 탈퇴 처리</button></fieldset>}
      <div role="status" aria-live="polite" className="form-status" data-kind={feedback?.kind}>{feedback?.text}</div>
      {refreshError && <p role="alert" className="form-status" data-kind="error">{refreshError}</p>}
      <h3>제재 이력</h3>{historyState === "loading" ? <p role="status">제재 이력을 조회 중입니다...</p> : historyState === "error" ? <p role="alert" className="form-status" data-kind="error">제재 이력 조회에 실패했습니다. {historyError} 새로고침해주세요.</p> : sanctions.length === 0 ? <p>제재 이력이 없습니다.</p> : <ul>{sanctions.map((item: Sanction): ReactElement => <li key={item.id}>{text(item.action)} · {date(item.createdAt)} · {item.actor}<p>{item.reason ?? "탈퇴 후 사유 익명화됨"}</p>{item.action === "BLOCK" && <p>차단 종료: {item.blockedUntil ? date(item.blockedUntil) : "기한 없음"}</p>}</li>)}</ul>}
    </section>}
  </main>;
}
