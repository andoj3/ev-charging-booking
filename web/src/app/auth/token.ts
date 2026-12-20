import { Role, isRole } from './roles';

export interface TokenClaims {
  role: Role;
  exp: number;
}

// Display only: the signature is checked by the gateway and the services, not here.
export function readClaims(token: string): TokenClaims | null {
  const parts = token.split('.');
  if (parts.length !== 3 || parts.some((part) => part === '')) {
    return null;
  }
  try {
    const payload: unknown = JSON.parse(decodeBase64Url(parts[1]));
    if (typeof payload !== 'object' || payload === null) {
      return null;
    }
    const { role, exp } = payload as Record<string, unknown>;
    if (!isRole(role) || typeof exp !== 'number' || !Number.isFinite(exp)) {
      return null;
    }
    return { role, exp };
  } catch {
    return null;
  }
}

export function isExpired(exp: number, nowMs: number = Date.now()): boolean {
  return exp * 1000 <= nowMs;
}

function decodeBase64Url(segment: string): string {
  const base64 = segment.replace(/-/g, '+').replace(/_/g, '/');
  const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, '=');
  const bytes = Uint8Array.from(atob(padded), (char) => char.charCodeAt(0));
  return new TextDecoder().decode(bytes);
}
