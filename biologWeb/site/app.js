(function initializeAccountDeletionPage() {
  "use strict";

  const config = window.BIOLOG_SITE_CONFIG;
  const apiBaseUrl = config?.apiBaseUrl?.trim()?.replace(/\/$/, "");
  const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
  const form = document.querySelector("[data-deletion-form]");
  const nicknameInput = form?.elements.namedItem("nickname");
  const emailInput = form?.elements.namedItem("recoveryEmail");
  const codeInput = form?.elements.namedItem("verificationCode");
  const consentInput = form?.elements.namedItem("agreedToDeletion");
  const sendCodeButton = document.querySelector("[data-send-code]");
  const submitButton = document.querySelector("[data-submit-request]");
  const verificationFields = document.querySelector("[data-verification-fields]");
  const status = document.querySelector("[data-form-status]");
  let requestInFlight = false;
  let identityVersion = 0;
  if (!form || !apiBaseUrl) {
    document.body.dataset.configurationError = "true";
    setStatus("탈퇴 요청 기능 설정을 확인해 주세요.", "error");
    disableForm();
    return;
  }

  nicknameInput?.addEventListener("input", resetVerificationAfterIdentityChange);
  emailInput?.addEventListener("input", resetVerificationAfterIdentityChange);

  sendCodeButton?.addEventListener("click", async () => {
    if (requestInFlight) {
      return;
    }
    const nickname = normalizedNickname();
    const recoveryEmail = normalizedEmail();
    if (nickname.length < 2 || nickname.length > 20) {
      setStatus("현재 닉네임을 2~20자로 입력해 주세요.", "error");
      nicknameInput?.focus();
      return;
    }
    if (!emailPattern.test(recoveryEmail)) {
      setStatus("올바른 복구 이메일을 입력해 주세요.", "error");
      emailInput?.focus();
      return;
    }

    const requestIdentityVersion = identityVersion;
    setBusy(sendCodeButton, true, "전송 중...");
    setStatus("", "");
    try {
      const response = await postJson("/api/account-deletion/verifications", {
        nickname,
        recoveryEmail,
      });
      if (requestIdentityVersion !== identityVersion) {
        return;
      }
      if (!response.ok) {
        throw new Error(await responseMessage(response));
      }
      if (requestIdentityVersion !== identityVersion) {
        return;
      }
      verificationFields.hidden = false;
      setStatus(
        "입력한 계정 정보가 확인되면 인증번호를 전송했습니다. 받지 못했다면 닉네임과 복구 이메일을 다시 확인해 주세요.",
        "success",
      );
      codeInput?.focus();
    } catch (error) {
      if (requestIdentityVersion === identityVersion) {
        setStatus(error instanceof Error ? error.message : "인증번호를 전송하지 못했습니다.", "error");
      }
    } finally {
      setBusy(sendCodeButton, false, "인증번호 다시 받기");
    }
  });

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (requestInFlight) {
      return;
    }
    const recoveryEmail = normalizedEmail();
    const nickname = normalizedNickname();
    const verificationCode = codeInput?.value.trim() || "";

    if (verificationFields.hidden || nickname.length < 2 || nickname.length > 20
        || !emailPattern.test(recoveryEmail)) {
      setStatus("계정 정보를 확인하고 인증번호를 먼저 받아주세요.", "error");
      return;
    }

    if (!/^\d{6}$/.test(verificationCode)) {
      setStatus("이메일로 받은 6자리 인증번호를 입력해 주세요.", "error");
      codeInput?.focus();
      return;
    }
    if (!consentInput?.checked) {
      setStatus("삭제 안내를 확인하고 동의해 주세요.", "error");
      consentInput?.focus();
      return;
    }

    const requestIdentityVersion = identityVersion;
    setBusy(submitButton, true, "접수 중...");
    setStatus("", "");
    try {
      const response = await postJson("/api/account-deletion/requests", {
        nickname,
        recoveryEmail,
        verificationCode,
        agreedToDeletion: true,
      });
      if (requestIdentityVersion !== identityVersion) {
        return;
      }
      if (!response.ok) {
        throw new Error(await responseMessage(response));
      }
      if (requestIdentityVersion !== identityVersion) {
        return;
      }
      form.reset();
      verificationFields.hidden = true;
      setStatus(
        "계정 접근이 즉시 차단되었으며 관련 데이터 삭제가 시작되었습니다. 삭제는 최대 7일 이내 완료됩니다.",
        "success",
      );
    } catch (error) {
      if (requestIdentityVersion === identityVersion) {
        setStatus(error instanceof Error ? error.message : "탈퇴 요청을 접수하지 못했습니다.", "error");
      }
    } finally {
      setBusy(submitButton, false, "탈퇴 요청 접수하기");
    }
  });

  function normalizedEmail() {
    return emailInput?.value.trim().toLowerCase() || "";
  }

  function normalizedNickname() {
    return nicknameInput?.value.trim() || "";
  }

  function resetVerificationAfterIdentityChange() {
    identityVersion += 1;
    if (verificationFields.hidden) {
      return;
    }
    verificationFields.hidden = true;
    if (codeInput) {
      codeInput.value = "";
    }
    if (consentInput) {
      consentInput.checked = false;
    }
    setStatus("계정 정보가 변경되었습니다. 인증번호를 다시 받아주세요.", "");
  }

  async function postJson(path, body) {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 15_000);
    try {
      return await fetch(`${apiBaseUrl}${path}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body),
        signal: controller.signal,
      });
    } catch (error) {
      if (controller.signal.aborted) {
        throw new Error("요청 시간이 초과되었습니다. 다시 시도해 주세요.");
      }
      throw error;
    } finally {
      clearTimeout(timeout);
    }
  }

  async function responseMessage(response) {
    try {
      const problem = await response.json();
      if (typeof problem.detail === "string" && problem.detail.trim()) {
        return problem.detail;
      }
    } catch (_error) {
      // 응답 본문이 없거나 JSON이 아니면 상태 코드에 맞는 기본 문구를 사용합니다.
    }
    return response.status >= 500
      ? "서버 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."
      : "입력값을 확인해 주세요.";
  }

  function setStatus(message, kind) {
    if (!status) {
      return;
    }
    status.textContent = message;
    status.dataset.kind = kind;
  }

  function setBusy(button, busy, label) {
    requestInFlight = busy;
    for (const element of form.elements) {
      element.disabled = busy;
    }
    if (!button) {
      return;
    }
    button.disabled = busy;
    button.textContent = label;
  }

  function disableForm() {
    for (const element of form?.elements || []) {
      element.disabled = true;
    }
  }
})();
