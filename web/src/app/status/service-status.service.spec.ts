import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Subscription } from 'rxjs';
import { POLL_MS, SERVICES, ServiceStatus, ServiceStatusService, TIMEOUT_MS } from './service-status.service';

describe('ServiceStatusService', () => {
  let http: HttpTestingController;
  let sub: Subscription;
  let latest: ServiceStatus[];

  const find = (name: string) => latest.find((s) => s.name === name)!;

  const answer = (failing: string[] = []) => {
    for (const s of SERVICES) {
      const req = http.expectOne(s.path);
      if (failing.includes(s.name)) {
        req.flush('error', { status: 503, statusText: 'Service Unavailable' });
      } else {
        req.flush({ service: s.name });
      }
    }
  };

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-05T10:00:00Z'));
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    sub = TestBed.inject(ServiceStatusService).statuses$.subscribe((s) => (latest = s));
  });

  afterEach(() => {
    sub.unsubscribe();
    vi.useRealTimers();
  });

  it('starts every service as checking', () => {
    expect(latest.map((s) => s.state)).toEqual(['checking', 'checking', 'checking', 'checking']);
  });

  it('marks all services up when they answer', () => {
    vi.advanceTimersByTime(1);
    answer();
    expect(latest.every((s) => s.state === 'up')).toBe(true);
    expect(latest.every((s) => s.lastUpdated !== null)).toBe(true);
  });

  // TC-009
  it('marks only the failing service down and keeps its last update time', () => {
    vi.advanceTimersByTime(1);
    answer();
    const firstUpdate = find('Station').lastUpdated;

    vi.advanceTimersByTime(POLL_MS);
    answer(['Station']);

    expect(find('Station').state).toBe('down');
    expect(find('Station').lastUpdated).toEqual(firstUpdate);
    expect(find('Station').downSince).not.toBeNull();
    for (const name of ['Authentication', 'Booking', 'Analytics']) {
      expect(find(name).state).toBe('up');
      expect(find(name).lastUpdated!.getTime()).toBeGreaterThan(firstUpdate!.getTime());
    }
  });

  it('marks a service down when it does not answer within the timeout', () => {
    vi.advanceTimersByTime(1);
    for (const s of SERVICES) {
      if (s.name === 'Booking') continue;
      http.expectOne(s.path).flush({});
    }
    vi.advanceTimersByTime(TIMEOUT_MS);

    expect(find('Booking').state).toBe('down');
    expect(find('Authentication').state).toBe('up');
  });

  it('recovers when the service answers again', () => {
    vi.advanceTimersByTime(1);
    answer(['Analytics']);
    vi.advanceTimersByTime(POLL_MS);
    answer();

    expect(find('Analytics').state).toBe('up');
    expect(find('Analytics').downSince).toBeNull();
  });
});
