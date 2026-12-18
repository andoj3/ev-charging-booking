import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, map, of, switchMap } from 'rxjs';
import { ROLE_LABEL, Role } from './roles';
import { isExpired, readClaims } from './token';

export type SessionState = 'active' | 'expired' | 'none';

export const TOKEN_KEY = 'ev-access-token';

export class InvalidTokenError extends Error {}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly tokenSignal = signal<string | null>(null);
  private readonly nameSignal = signal<string | null>(null);
  private ended: 'expired' | 'none' = 'none';

  readonly token = this.tokenSignal.asReadonly();
  readonly displayName = this.nameSignal.asReadonly();
  readonly role = computed<Role | null>(() => {
    const token = this.tokenSignal();
    return token ? (readClaims(token)?.role ?? null) : null;
  });
  readonly roleLabel = computed(() => {
    const role = this.role();
    return role ? ROLE_LABEL[role] : null;
  });
  readonly loggedIn = computed(() => this.role() !== null);

  restore(): void {
    const stored = sessionStorage.getItem(TOKEN_KEY);
    if (stored === null) {
      return;
    }
    const claims = readClaims(stored);
    if (claims === null) {
      this.clear('none');
    } else if (isExpired(claims.exp)) {
      this.clear('expired');
    } else {
      this.tokenSignal.set(stored);
      this.loadAccount();
    }
  }

  takeSessionState(): SessionState {
    const token = this.tokenSignal();
    if (token !== null) {
      const claims = readClaims(token);
      if (claims !== null && !isExpired(claims.exp)) {
        return 'active';
      }
      this.clear('expired');
    }
    const result = this.ended;
    this.ended = 'none';
    return result;
  }

  login(email: string, password: string): Observable<Role> {
    return this.http
      .post<{ accessToken?: unknown }>('/api/auth/login', { email, password })
      .pipe(map((response) => this.accept(response.accessToken)));
  }

  // Null means the account exists but the automatic login failed.
  register(email: string, displayName: string, password: string): Observable<Role | null> {
    return this.http.post('/api/auth/register', { email, password, displayName }).pipe(
      switchMap(() =>
        this.login(email, password).pipe(
          catchError(() => {
            void this.router.navigate(['/login'], {
              queryParams: { reason: 'registered' },
              state: { email },
            });
            return of(null);
          }),
        ),
      ),
    );
  }

  logout(): void {
    this.clear('none');
    void this.router.navigate(['/login']);
  }

  // Only ends the session the failing request belonged to.
  expire(sentToken: string): void {
    if (this.tokenSignal() !== sentToken) {
      return;
    }
    this.clear('none');
    void this.router.navigate(['/login'], { queryParams: { reason: 'expired' } });
  }

  loadAccount(): void {
    const token = this.tokenSignal();
    if (token === null) {
      return;
    }
    this.http.get<{ displayName?: unknown }>('/api/auth/me').subscribe({
      next: (account) => {
        if (this.tokenSignal() === token && typeof account.displayName === 'string') {
          this.nameSignal.set(account.displayName);
        }
      },
      // The header then shows the role label only; a 401 is handled by the interceptor.
      error: () => undefined,
    });
  }

  private accept(token: unknown): Role {
    const claims = typeof token === 'string' ? readClaims(token) : null;
    if (typeof token !== 'string' || claims === null || isExpired(claims.exp)) {
      throw new InvalidTokenError();
    }
    sessionStorage.setItem(TOKEN_KEY, token);
    this.tokenSignal.set(token);
    this.nameSignal.set(null);
    this.ended = 'none';
    this.loadAccount();
    return claims.role;
  }

  private clear(reason: 'expired' | 'none'): void {
    sessionStorage.removeItem(TOKEN_KEY);
    this.tokenSignal.set(null);
    this.nameSignal.set(null);
    this.ended = reason;
  }
}
