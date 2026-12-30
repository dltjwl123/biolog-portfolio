export function firstRouteParameter(
  value: string | string[] | undefined,
): string | null {
  const parameter = Array.isArray(value) ? value[0] : value;
  return parameter?.trim() || null;
}
