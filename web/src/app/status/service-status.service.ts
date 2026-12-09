import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, combineLatest, map, of, scan, startWith, switchMap, timeout, timer } from 'rxjs';

export type ServiceState = 'checking' | 'up' | 'down';

export interface ServiceStatus {
  name: string;
  state: ServiceState;
  responseMs: number | null;
  lastUpdated: Date | null;
  downSince: Date | null;
}

interface CheckResult {
  ok: boolean;
  at: Date;
  ms: number;
}

export const POLL_MS = 5000;
export const TIMEOUT_MS = 3000;

export const SERVICES = [
  { name: 'Authentication', path: '/api/auth/ping' },
  { name: 'Station', path: '/api/stations/ping' },
  { name: 'Booking', path: '/api/bookings/ping' },
  { name: 'Analytics', path: '/api/analytics/ping' },
];

@Injectable({ providedIn: 'root' })
export class ServiceStatusService {
  private readonly http = inject(HttpClient);

  readonly statuses$: Observable<ServiceStatus[]> = combineLatest(
    SERVICES.map((s) => this.poll(s.name, s.path)),
  );

  private poll(name: string, path: string): Observable<ServiceStatus> {
    const initial: ServiceStatus = { name, state: 'checking', responseMs: null, lastUpdated: null, downSince: null };
    return timer(0, POLL_MS).pipe(
      switchMap(() => this.check(path)),
      scan((prev, r): ServiceStatus => {
        if (r.ok) {
          return { ...prev, state: 'up', responseMs: r.ms, lastUpdated: r.at, downSince: null };
        }
        return { ...prev, state: 'down', responseMs: null, downSince: prev.downSince ?? r.at };
      }, initial),
      startWith(initial),
    );
  }

  private check(path: string): Observable<CheckResult> {
    const started = performance.now();
    return this.http.get(path).pipe(
      timeout(TIMEOUT_MS),
      map(() => ({ ok: true, at: new Date(), ms: Math.round(performance.now() - started) })),
      catchError(() => of({ ok: false, at: new Date(), ms: 0 })),
    );
  }
}
