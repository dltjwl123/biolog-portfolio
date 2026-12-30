import {
  useCallback,
  useEffect,
  useRef,
  useState,
} from "react";

import {
  confirmEmailVerification,
  confirmRecoveryEmailVerification,
  sendEmailVerification,
  sendRecoveryEmailVerification,
} from "@/api/auth";
import { ApiError } from "@/api/client";
import { useVerificationCountdown } from "@/features/auth/hooks/useVerificationCountdown";
import {
  isValidEmail,
  isValidVerificationCode,
  normalizeEmail,
} from "@/features/auth/validation";

interface VerificationOperation {
  email: string;
  id: number;
}

export type EmailVerificationPurpose = "email-signup" | "recovery-email";

export function useEmailVerification(
  email: string,
  purpose: EmailVerificationPurpose,
) {
  const normalizedEmail = normalizeEmail(email);
  const currentEmailRef = useRef(normalizedEmail);
  const operationIdRef = useRef(0);
  const operationActiveRef = useRef(false);
  const mountedRef = useRef(true);
  const [code, setCode] = useState("");
  const { remainingSeconds, setRemainingSeconds, getRemainingSeconds } =
    useVerificationCountdown();
  const [requested, setRequested] = useState(false);
  const [verified, setVerified] = useState(false);
  const [requestError, setRequestError] = useState("");
  const [codeError, setCodeError] = useState("");
  const [message, setMessage] = useState("");
  const [isSending, setIsSending] = useState(false);
  const [isConfirming, setIsConfirming] = useState(false);
  const [failedCodeAttempts, setFailedCodeAttempts] = useState(0);
  const [attemptLimitReached, setAttemptLimitReached] = useState(false);

  const resetForEmail = useCallback((value: string): void => {
    const nextEmail = normalizeEmail(value);
    if (nextEmail === currentEmailRef.current) {
      return;
    }

    currentEmailRef.current = nextEmail;
    operationIdRef.current += 1;
    operationActiveRef.current = false;
    setCode("");
    setRemainingSeconds(0);
    setRequested(false);
    setVerified(false);
    setRequestError("");
    setCodeError("");
    setMessage("");
    setIsSending(false);
    setIsConfirming(false);
    setFailedCodeAttempts(0);
    setAttemptLimitReached(false);
  }, [setRemainingSeconds]);

  const isCurrentOperation = useCallback(
    (operation: VerificationOperation): boolean =>
      mountedRef.current &&
      operation.id === operationIdRef.current &&
      operation.email === currentEmailRef.current,
    [],
  );

  const beginOperation = useCallback((): VerificationOperation | null => {
    if (operationActiveRef.current) {
      return null;
    }
    operationActiveRef.current = true;
    operationIdRef.current += 1;
    return { email: currentEmailRef.current, id: operationIdRef.current };
  }, []);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      operationIdRef.current += 1;
      operationActiveRef.current = false;
    };
  }, []);

  const send = useCallback(async (): Promise<void> => {
    if (!isValidEmail(currentEmailRef.current)) {
      return;
    }
    const operation = beginOperation();
    if (!operation) {
      return;
    }

    setIsSending(true);
    setRequestError("");
    setCodeError("");
    setMessage("");

    try {
      const response =
        purpose === "recovery-email"
          ? await sendRecoveryEmailVerification(operation.email)
          : await sendEmailVerification(operation.email);
      if (!isCurrentOperation(operation)) {
        return;
      }
      if (
        !Number.isFinite(response.expiresInSeconds) ||
        response.expiresInSeconds <= 0
      ) {
        throw new ApiError(
          "인증 코드를 보내지 못했어요. 다시 시도해주세요.",
          undefined,
          "invalid-response",
        );
      }
      setRemainingSeconds(response.expiresInSeconds);
      setRequested(true);
      setVerified(false);
      setCode("");
      setFailedCodeAttempts(0);
      setAttemptLimitReached(false);
      setMessage("인증 코드를 이메일로 전송했습니다.");
    } catch (error: unknown) {
      if (!isCurrentOperation(operation)) {
        return;
      }
      setRequestError(
        error instanceof ApiError
          ? error.message
          : "인증 코드 전송에 실패했습니다.",
      );
    } finally {
      if (isCurrentOperation(operation)) {
        operationActiveRef.current = false;
        setIsSending(false);
      }
    }
  }, [beginOperation, isCurrentOperation, purpose, setRemainingSeconds]);

  const confirm = useCallback(async (): Promise<void> => {
    if (!isValidVerificationCode(code) || getRemainingSeconds() <= 0) {
      return;
    }
    const operation = beginOperation();
    if (!operation) {
      return;
    }

    setIsConfirming(true);
    setCodeError("");
    try {
      const response =
        purpose === "recovery-email"
          ? await confirmRecoveryEmailVerification(operation.email, code)
          : await confirmEmailVerification(operation.email, code);
      if (!isCurrentOperation(operation)) {
        return;
      }
      if (!response.verified) {
        throw new ApiError(
          "이메일 인증이 완료되지 않았습니다.",
          undefined,
          "invalid-response",
        );
      }
      setVerified(true);
      setFailedCodeAttempts(0);
      setRemainingSeconds(0);
      setMessage("이메일 인증이 완료되었습니다.");
    } catch (error: unknown) {
      if (!isCurrentOperation(operation)) {
        return;
      }
      if (error instanceof ApiError && error.status === 400) {
        const nextFailedAttempts = failedCodeAttempts + 1;
        setFailedCodeAttempts(nextFailedAttempts);
        if (nextFailedAttempts >= 5) {
          setAttemptLimitReached(true);
          setCodeError("");
          return;
        }
      }
      setCodeError(
        error instanceof ApiError
          ? error.message
          : "인증 코드 확인에 실패했습니다.",
      );
    } finally {
      if (isCurrentOperation(operation)) {
        operationActiveRef.current = false;
        setIsConfirming(false);
      }
    }
  }, [
    beginOperation,
    code,
    failedCodeAttempts,
    isCurrentOperation,
    purpose,
    getRemainingSeconds,
    setRemainingSeconds,
  ]);

  const changeCode = useCallback((value: string): void => {
    setCode(value);
    setCodeError("");
  }, []);

  const resetAfterAttemptLimit = useCallback((): void => {
    operationIdRef.current += 1;
    operationActiveRef.current = false;
    setCode("");
    setRemainingSeconds(0);
    setRequested(false);
    setVerified(false);
    setRequestError("");
    setCodeError("");
    setMessage("");
    setIsSending(false);
    setIsConfirming(false);
    setFailedCodeAttempts(0);
    setAttemptLimitReached(false);
  }, [setRemainingSeconds]);

  return {
    attemptLimitReached,
    code,
    codeError:
      requested && !verified && remainingSeconds === 0
        ? "인증 시간이 만료되었습니다. 코드를 다시 요청해주세요."
        : codeError,
    confirm,
    isBusy: isSending || isConfirming,
    isConfirming,
    isSending,
    message,
    remainingSeconds,
    requestError,
    requested,
    resetAfterAttemptLimit,
    resetForEmail,
    send,
    setCode: changeCode,
    verified,
  };
}
