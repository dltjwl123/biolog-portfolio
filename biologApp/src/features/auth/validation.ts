export const EMAIL_MAX_LENGTH = 254;
export const PASSWORD_MIN_LENGTH = 8;
export const PASSWORD_MAX_LENGTH = 20;
export const NICKNAME_MIN_LENGTH = 2;
export const NICKNAME_MAX_LENGTH = 20;
export const VERIFICATION_CODE_LENGTH = 6;
export const DESCRIPTION_MAX_LENGTH = 500;

const EMAIL_PATTERN = /^\S+@\S+\.\S+$/;
const VERIFICATION_CODE_PATTERN = /^\d{6}$/;

export function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
}

export function isValidEmail(email: string): boolean {
  const normalizedEmail = normalizeEmail(email);
  return (
    normalizedEmail.length > 0 &&
    normalizedEmail.length <= EMAIL_MAX_LENGTH &&
    EMAIL_PATTERN.test(normalizedEmail)
  );
}

export function isValidPassword(password: string): boolean {
  return (
    password.length >= PASSWORD_MIN_LENGTH &&
    password.length <= PASSWORD_MAX_LENGTH
  );
}

export function isValidNickname(nickname: string): boolean {
  const normalizedNickname = nickname.trim();
  return (
    normalizedNickname.length >= NICKNAME_MIN_LENGTH &&
    normalizedNickname.length <= NICKNAME_MAX_LENGTH
  );
}

export function isValidVerificationCode(code: string): boolean {
  return VERIFICATION_CODE_PATTERN.test(code);
}

export function countUnicodeCharacters(value: string): number {
  return Array.from(value).length;
}

export function limitDescription(value: string): string {
  return Array.from(value).slice(0, DESCRIPTION_MAX_LENGTH).join("");
}

export function formatRemainingTime(totalSeconds: number): string {
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = totalSeconds % 60;
  return `${minutes}:${seconds.toString().padStart(2, "0")}`;
}
