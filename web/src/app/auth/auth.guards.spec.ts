import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, CanActivateFn, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { routes } from '../app.routes';
import { guestOnly, homeRedirect } from './auth.guards';
import { AuthService, TOKEN_KEY } from './auth.service';
import { fakeToken, secondsFromNow } from '../../testing/fake-token';
import { NO_ACCESS_MESSAGE } from './no-access';
import { ROLE_HOME, ROLES, Role } from './roles';

describe('route guards', () => {
  let router: Router;
  let open: ReturnType<typeof vi.fn>;

  const store = (role: string, seconds = 3600) =>
    sessionStorage.setItem(TOKEN_KEY, fakeToken({ role, exp: secondsFromNow(seconds) }));

  const run = (guard: CanActivateFn): boolean | string => {
    const result = TestBed.runInInjectionContext(() =>
      guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );
    return result instanceof UrlTree ? router.serializeUrl(result) : (result as boolean);
  };

  const start = () => TestBed.inject(AuthService).restore();

  const protectedRoutes: Record<string, Role> = {
    '/map': 'DRIVER',
    '/bookings': 'DRIVER',
    '/my-stations': 'STATION_ADMIN',
    '/admin/accounts': 'SUPER_ADMIN',
  };

  const guardFor = (path: string) => {
    const route = routes.find((r) => `/${r.path}` === path)!;
    return route.canActivate![0] as CanActivateFn;
  };

  beforeEach(() => {
    sessionStorage.clear();
    open = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open } },
      ],
    });
    router = TestBed.inject(Router);
  });

  afterEach(() => {
    TestBed.inject(HttpTestingController).match(() => true);
  });

  describe('logged out', () => {
    it.each(Object.keys(protectedRoutes))('sends %s to the login screen', (path) => {
      start();
      expect(run(guardFor(path))).toBe('/login');
    });

    it('sends the root to the login screen', () => {
      start();
      expect(run(homeRedirect)).toBe('/login');
    });

    it('lets a visitor open the login and register screens', () => {
      start();
      expect(run(guestOnly)).toBe(true);
    });

    it('leaves the status page open to everyone', () => {
      const status = routes.find((r) => r.path === 'status')!;
      expect(status.canActivate).toBeUndefined();
    });

    it('sends a protected page to the login screen with the expiry notice after an expired token', () => {
      store('DRIVER', -30);
      start();
      expect(run(guardFor('/map'))).toBe('/login?reason=expired');
    });

    it('shows the expiry notice only once', () => {
      store('DRIVER', -30);
      start();
      expect(run(guardFor('/map'))).toBe('/login?reason=expired');
      expect(run(guardFor('/map'))).toBe('/login');
    });

    it('sends the root to the login screen with the expiry notice after an expired token', () => {
      store('DRIVER', -30);
      start();
      expect(run(homeRedirect)).toBe('/login?reason=expired');
    });
  });

  describe('role matrix', () => {
    for (const role of ROLES) {
      for (const [path, allowedRole] of Object.entries(protectedRoutes)) {
        const allowed = role === allowedRole;
        it(`${role} ${allowed ? 'may open' : 'is sent home from'} ${path}`, () => {
          store(role);
          start();
          const result = run(guardFor(path));

          if (allowed) {
            expect(result).toBe(true);
            expect(open).not.toHaveBeenCalled();
          } else {
            expect(result).toBe(ROLE_HOME[role]);
            expect(open).toHaveBeenCalledTimes(1);
            expect(open.mock.calls[0][0]).toBe(NO_ACCESS_MESSAGE);
          }
        });
      }
    }

    it('notices a token that expired after the page loaded', () => {
      vi.useFakeTimers();
      try {
        store('DRIVER', 60);
        start();
        expect(run(guardFor('/map'))).toBe(true);

        vi.advanceTimersByTime(61_000);

        expect(run(guardFor('/map'))).toBe('/login?reason=expired');
      } finally {
        vi.useRealTimers();
      }
    });
  });

  describe('guest only and root', () => {
    it.each(ROLES.map((role) => [role, ROLE_HOME[role]]))(
      'sends a logged-in %s from the login screen to %s',
      (role, home) => {
        store(role);
        start();
        expect(run(guestOnly)).toBe(home);
      },
    );

    it.each(ROLES.map((role) => [role, ROLE_HOME[role]]))(
      'sends the root to the home of a %s: %s',
      (role, home) => {
        store(role);
        start();
        expect(run(homeRedirect)).toBe(home);
      },
    );
  });
});
