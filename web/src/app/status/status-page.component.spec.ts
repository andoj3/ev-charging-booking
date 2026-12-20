import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { ServiceStatus, ServiceStatusService } from './service-status.service';
import { StatusPageComponent } from './status-page.component';

const at = new Date('2026-12-05T10:00:00Z');

const status = (name: string, state: ServiceStatus['state']): ServiceStatus => ({
  name,
  state,
  responseMs: state === 'up' ? 12 : null,
  lastUpdated: state === 'checking' ? null : at,
  downSince: state === 'down' ? at : null,
});

describe('StatusPageComponent', () => {
  const statuses$ = new BehaviorSubject<ServiceStatus[]>([]);

  const render = (list: ServiceStatus[]) => {
    statuses$.next(list);
    TestBed.configureTestingModule({
      imports: [StatusPageComponent],
      providers: [
        { provide: ServiceStatusService, useValue: { statuses$ } },
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    const fixture = TestBed.createComponent(StatusPageComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it('offers a way back to the app when nobody is logged in', () => {
    const el = render([status('Authentication', 'up')]);
    expect(el.querySelector('app-brand a')?.getAttribute('href')).toBe('/');
  });

  it('shows a row per service with UP text', () => {
    const el = render([status('Authentication', 'up'), status('Station', 'up')]);
    expect(el.querySelectorAll('tr[mat-row]').length).toBe(2);
    expect(el.textContent).toContain('UP');
    expect(el.querySelector('[role="alert"]')).toBeNull();
  });

  it('shows a banner naming the service that is down', () => {
    const el = render([
      status('Authentication', 'up'),
      status('Station', 'up'),
      status('Booking', 'down'),
      status('Analytics', 'up'),
    ]);
    const banner = el.querySelector('[role="alert"]');
    expect(banner?.textContent).toContain('Booking');
    expect(el.querySelectorAll('tr.down').length).toBe(1);
    expect(el.textContent).toContain('unreachable since');
  });

  it('says the gateway may be unreachable when every service is down', () => {
    const el = render([
      status('Authentication', 'down'),
      status('Station', 'down'),
      status('Booking', 'down'),
      status('Analytics', 'down'),
    ]);
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('gateway');
  });
});
