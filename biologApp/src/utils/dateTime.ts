export type DateMonthStyle = "numeric" | "short" | "long";

const KOREAN_LOCALE = "ko-KR";
const INVALID_DATE_FALLBACK = "-";

function parseDate(value: string): Date | null {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date;
}

export function formatLocalDate(
  value: string,
  month: DateMonthStyle = "short",
): string {
  const date = parseDate(value);
  if (date === null) {
    return INVALID_DATE_FALLBACK;
  }
  return date.toLocaleDateString(KOREAN_LOCALE, {
    year: "numeric",
    month,
    day: "numeric",
  });
}

export function formatLocalDateTime(value: string): string {
  const date = parseDate(value);
  if (date === null) {
    return INVALID_DATE_FALLBACK;
  }
  return date.toLocaleString(KOREAN_LOCALE, {
    year: "numeric",
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}
