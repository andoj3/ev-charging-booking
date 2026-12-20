import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { authInterceptor } from './auth.interceptor';
import { AuthService, TOKEN_KEY } from './auth.service';
import { fakeToken, secondsFromNow } from '../../testing/fake-token';
import { NO_ACCESS_MESSAGE } from './no-access';

describe('authInterceptor', () => {
  let http: HttpTestingController;
  let client: HttpClient;
  let auth: AuthService;
  let open: ReturnType<typeof vi.fn>;
  let navigate: ReturnType<typeof vi.spyOn>;

  const newToken = (role = 'DRIVER') => fakeToken({ role, exp: secondsFromNow(3600), jti: Math.random() });

  const logInWith = (token: string) => {
    sessionStorage.setItem(TOKEN_KEY, token);
    auth.restore();
    http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
  };

  beforeEach(() => {
    sessionStorage.clear();
    open = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
    auth = TestBed.inject(AuthService);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });

  afterEach(() => http.verify());

  describe('sending the token', () => {
    it('adds the bearer header to api calls when logged in', () => {
      const token = newToken();
      logInWith(token);

      client.get('/api/auth/me').subscribe();
      client.get('/api/stations').subscribe();
      client.post('/api/bookings', {}).subscribe();

      for (const req of [
        http.expectOne('/api/auth/me'),
        http.expectOne('/api/stations'),
        http.expectOne('/api/bookings'),
      ]) {
        expect(req.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
      }
    });

    it('leaves out the header on login and register', () => {
      logInWith(newToken());

      client.post('/api/auth/login', {}).subscribe();
      client.post('/api/auth/register', {}).subscribe();

      expect(http.expectOne('/api/auth/login').request.headers.has('Authorization')).toBe(false);
      expect(http.expectOne('/api/auth/register').request.headers.has('Authorization')).toBe(false);
    });

    it('leaves out the header on urls that are not api calls', () => {
      logInWith(newToken());

      client.get('/assets/logo.svg').subscribe();
      client.get('https://fonts.example.com/api/css').subscribe();

      expect(http.expectOne('/assets/logo.svg').request.headers.has('Authorization')).toBe(false);
      expect(http.expectOne('https://fonts.example.com/api/css').request.headers.has('Authorization')).toBe(false);
    });

    it('leaves out the header when logged out', () => {
      client.get('/api/stations').subscribe({ error: () => undefined });
      expect(http.expectOne('/api/stations').request.headers.has('Authorization')).toBe(false);
    });
  });

  describe('401', () => {
    it('ends the session once, even when three calls fail together', () => {
      logInWith(newToken());
      for (const url of ['/api/a', '/api/b', '/api/c']) {
        client.get(url).subscribe({ error: () => undefined });
      }

      for (const url of ['/api/a', '/api/b', '/api/c']) {
        http.expectOne(url).flush({}, { status: 401, statusText: 'Unauthorized' });
      }

      expect(sessionStorage.getItem(TOKEN_KEY)).toBeNull();
      expect(auth.loggedIn()).toBe(false);
      expect(navigate).toHaveBeenCalledTimes(1);
      expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { reason: 'expired' } });
    });

    it('keeps a newer session when an old request fails late', () => {
      logInWith(newToken());
      client.get('/api/slow').subscribe({ error: () => undefined });
      const slow = http.expectOne('/api/slow');

      auth.logout();
      navigate.mockClear();
      const second = newToken();
      logInWith(second);
      slow.flush({}, { status: 401, statusText: 'Unauthorized' });

      expect(sessionStorage.getItem(TOKEN_KEY)).toBe(second);
      expect(auth.loggedIn()).toBe(true);
      expect(navigate).not.toHaveBeenCalled();
    });

    it('does not treat a failed login as an expired session', () => {
      client.post('/api/auth/login', {}).subscribe({ error: () => undefined });
      http.expectOne('/api/auth/login').flush({}, { status: 401, statusText: 'Unauthorized' });

      expect(navigate).not.toHaveBeenCalled();
      expect(open).not.toHaveBeenCalled();
    });

    it('does not delete a stored token because a login failed', () => {
      const token = newToken();
      logInWith(token);

      client.post('/api/auth/login', {}).subscribe({ error: () => undefined });
      http.expectOne('/api/auth/login').flush({}, { status: 401, statusText: 'Unauthorized' });

      expect(sessionStorage.getItem(TOKEN_KEY)).toBe(token);
    });

    it('passes the error on to the caller', () => {
      logInWith(newToken());
      let status: number | undefined;
      client.get('/api/a').subscribe({ error: (e) => (status = e.status) });
      http.expectOne('/api/a').flush({}, { status: 401, statusText: 'Unauthorized' });
      expect(status).toBe(401);
    });
  });

  describe('403, 503 and no answer', () => {
    it('shows the no-access message on 403 and keeps the user logged in', () => {
      const token = newToken();
      logInWith(token);

      client.get('/api/admin/accounts').subscribe({ error: () => undefined });
      http.expectOne('/api/admin/accounts').flush({}, { status: 403, statusText: 'Forbidden' });

      expect(open).toHaveBeenCalledTimes(1);
      expect(open.mock.calls[0][0]).toBe(NO_ACCESS_MESSAGE);
      expect(sessionStorage.getItem(TOKEN_KEY)).toBe(token);
      expect(navigate).not.toHaveBeenCalled();
    });

    it('stays quiet on 503', () => {
      const token = newToken();
      logInWith(token);

      client.get('/api/stations').subscribe({ error: () => undefined });
      http.expectOne('/api/stations').flush({}, { status: 503, statusText: 'Service Unavailable' });

      expect(open).not.toHaveBeenCalled();
      expect(navigate).not.toHaveBeenCalled();
      expect(sessionStorage.getItem(TOKEN_KEY)).toBe(token);
    });

    it('stays quiet when nothing answers', () => {
      const token = newToken();
      logInWith(token);

      client.get('/api/stations').subscribe({ error: () => undefined });
      http.expectOne('/api/stations').error(new ProgressEvent('error'));

      expect(open).not.toHaveBeenCalled();
      expect(navigate).not.toHaveBeenCalled();
      expect(sessionStorage.getItem(TOKEN_KEY)).toBe(token);
    });

    it('does not show the message for a 403 on login', () => {
      client.post('/api/auth/login', {}).subscribe({ error: () => undefined });
      http.expectOne('/api/auth/login').flush({}, { status: 403, statusText: 'Forbidden' });

      expect(open).not.toHaveBeenCalled();
    });
  });
});
