// Turns a Clerk session JWT into a Clerk user id. Only the user id is kept.
import { fromB64url } from './util.ts';

export interface IdentityVerifier {
  verify(token: string): Promise<string | null>;
}

interface Jwk { kid: string; kty: string; n: string; e: string; alg?: string }

/** Verifies Clerk session tokens (RS256) against the instance's JWKS. No Clerk secret needed. */
export class ClerkVerifier implements IdentityVerifier {
  private keys: Map<string, CryptoKey> = new Map();
  private fetchedAt = 0;
  private issuer: string;
  private authorizedParties: string[];
  private fetcher: typeof fetch;
  private now: () => number;
  /** issuer is the Clerk instance URL, e.g. https://clerk.codexmeter.app */
  constructor(issuer: string, authorizedParties: string[] = [], fetcher: typeof fetch = fetch, now: () => number = Date.now) {
    this.issuer = issuer; this.authorizedParties = authorizedParties; this.fetcher = fetcher.bind(globalThis); this.now = now;
  }

  private async key(kid: string): Promise<CryptoKey | null> {
    if (!this.keys.has(kid) && this.now() - this.fetchedAt > 60_000) {
      const res = await this.fetcher(`${this.issuer.replace(/\/$/, '')}/.well-known/jwks.json`);
      if (res.ok) {
        const { keys } = (await res.json()) as { keys: Jwk[] };
        this.keys = new Map();
        for (const k of keys) {
          if (k.kty !== 'RSA') continue;
          this.keys.set(k.kid, await crypto.subtle.importKey('jwk', { kty: 'RSA', n: k.n, e: k.e, alg: 'RS256', ext: true }, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['verify']));
        }
        this.fetchedAt = this.now();
      }
    }
    return this.keys.get(kid) ?? null;
  }

  async verify(token: string): Promise<string | null> {
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    try {
      const header = JSON.parse(new TextDecoder().decode(fromB64url(parts[0])));
      const claims = JSON.parse(new TextDecoder().decode(fromB64url(parts[1])));
      if (header.alg !== 'RS256' || typeof header.kid !== 'string') return null;
      const key = await this.key(header.kid);
      if (!key) return null;
      const ok = await crypto.subtle.verify('RSASSA-PKCS1-v1_5', key, fromB64url(parts[2]), new TextEncoder().encode(`${parts[0]}.${parts[1]}`));
      if (!ok) return null;
      const t = Math.floor(this.now() / 1000);
      if (typeof claims.exp !== 'number' || claims.exp < t - 5) return null;
      if (typeof claims.nbf === 'number' && claims.nbf > t + 5) return null;
      if (claims.iss !== this.issuer.replace(/\/$/, '')) return null;
      if (this.authorizedParties.length && !this.authorizedParties.includes(claims.azp)) return null;
      return typeof claims.sub === 'string' && claims.sub.startsWith('user_') ? claims.sub : null;
    } catch {
      return null; // malformed token: treated as unauthenticated
    }
  }
}

/** Local development only: "dev:user_x" signs in as user_x. Never enabled in production config. */
export class DevVerifier implements IdentityVerifier {
  async verify(token: string) {
    const m = /^dev:(user_[A-Za-z0-9]{1,40})$/.exec(token);
    return m ? m[1] : null;
  }
}
