/** A stable code only (e.g. `auth/user-not-found`); messages can contain identifiers, so they never reach logs. */
export function errorCode(error: unknown): string {
  if (typeof error === "object" && error !== null && "code" in error) {
    const code = (error as { code: unknown }).code;
    if (typeof code === "string" || typeof code === "number") return String(code);
  }
  return "unknown";
}
