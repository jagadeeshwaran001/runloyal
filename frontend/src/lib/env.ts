/** Production builds must be configured explicitly; dev falls back to local placeholders. */
export function requiredEnv(name: string, value: string | undefined, devFallback: string): string {
  if (value) return value;
  if (import.meta.env.PROD) {
    throw new Error(`Missing required environment variable ${name}. Set it at build time (see .env.example).`);
  }
  return devFallback;
}
