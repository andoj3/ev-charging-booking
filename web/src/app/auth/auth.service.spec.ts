import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { authInterceptor } from './auth.interceptor';
import { AuthService, TOKEN_KEY } from './auth.service';
import { fakeToken, secondsFromNow } from '../../testing/fake-token';

describe('AuthService', () => {
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;

  const setup = () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    return TestBed.inject(AuthService);
  };

  const tokenFor = (role: string, seconds = 3600) => fakeToken({ role, exp: secondsFromNow(seconds) });

  beforeEach(() => {
    sessionStorage.clear();
    localStorage.clear();
  });

  afterEach(() => http.verify());

  describe('login', () => {
    it('stores the token, sets the role and loads the display name', () => {
      const auth = setup();
      const token = tokenFor('DRIVER');
      let role: string | undefined;

      auth.login('eleni@example.com', 'secret123').subscribe((r) => (role = r));
      const login = http.expectOne('/api/auth/login');
      expect(login.request.method).toBe('POST');
      expect(login.request.body).toEqual({ email: 'eleni@example.com', password: 'secret123' });
      expect(login.request.headers.has('Authorization')).toBe(false);
      login.flush({ accessToken: token, tokenType: 'Bearer' });

      expect(role).toBe('DRIVER');
      expect(sessionStorage.getItem(TOKEN_KEY)).toBe(token);
      expect(auth.role()).toBe('DRIVER');
      expect(auth.roleLabel()).toBe('Driver');
      expect(auth.loggedIn()).toBe(true);
      expect(auth.displayName()).toBeNull();

      const me = http.expectOne('/api/auth/me');
      expect(me.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
      me.flush({ displayName: 'Eleni P.' });
      expect(auth.displayName()).toBe('Eleni P.');
    });

    it('never stores the password', () => {
      const auth = setup();
      auth.login('eleni@example.com', 'secret123').subscribe();
      http.expectOne('/api/auth/login').flush({ accessToken: tokenFor('DRIVER') });
      http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });

      const everything = JSON.stringify({ ...sessionStorage }) + JSON.stringify({ ...localStorage });
      expect(everything).not.toContain('secret123');
    });

    it('stores nothing when the credentials are wrong', () => {
      const auth = setup();
      let status: number | undefined;
      auth.login('eleni@example.com', 'wrong').subscribe({ error: (e) => (status = e.status) });
      http.expectOne('/api/auth/login').flush({}, { status: 401, statusText: 'Unauthorized' });

      expect(status).toBe(401);
      expect(sessionStorage.length).toBe(0);
      expect(auth.loggedIn()).toBe(false);
    });

    it.each([
      ['no token', {}],
      ['a token that is not a token', { accessToken: 'abc' }],
      ['an expired token', { accessToken: fakeToken({ role: 'DRIVER', exp: secondsFromNow(-5) }) }],
    ])('fails and stores nothing when the answer has %s', (_label, body) => {
      const auth = setup();
      let failed = false;
      auth.login('eleni@example.com', 'secret123').subscribe({ error: () => (failed = true) });
      http.expectOne('/api/auth/login').flush(body);

      expect(failed).toBe(true);
      expect(sessionStorage.length).toBe(0);
      expect(auth.loggedIn()).toBe(false);
      http.expectNone('/api/auth/me');
    });
  });

  describe('restore', () => {
    it('logs in again from a valid stored token and asks for the name', () => {
      const token = tokenFor('SUPER_ADMIN');
      sessionStorage.setItem(TOKEN_KEY, token);
      const auth = setup();

      auth.restore();

      expect(auth.role()).toBe('SUPER_ADMIN');
      expect(auth.takeSessionState()).toBe('active');
      http.expectOne('/api/auth/me').flush({ displayName: 'Super Admin' });
      expect(auth.displayName()).toBe('Super Admin');
    });

    it('deletes an expired token and reports expired once', () => {
      sessionStorage.setItem(TOKEN_KEY, tokenFor('DRIVER', -10));
      const auth = setup();

      auth.restore();

      expect(sessionStorage.getItem(TOKEN_KEY)).toBeNull();
      expect(auth.loggedIn()).toBe(false);
      expect(auth.takeSessionState()).toBe('expired');
      expect(auth.takeSessionState()).toBe('none');
      http.expectNone('/api/auth/me');
    });

    it.each([
      ['garbage', 'garbage'],
      ['an unknown role', fakeToken({ role: 'OWNER', exp: secondsFromNow(60) })],
      ['no exp', fakeToken({ role: 'DRIVER' })],
    ])('deletes a stored token that is %s and reports none', (_label, stored) => {
      sessionStorage.setItem(TOKEN_KEY, stored);
      const auth = setup();

      auth.restore();

      expect(sessionStorage.getItem(TOKEN_KEY)).toBeNull();
      expect(auth.takeSessionState()).toBe('none');
      http.expectNone('/api/auth/me');
    });

    it('does nothing when nothing is stored', () => {
      const auth = setup();
      auth.restore();
      expect(auth.takeSessionState()).toBe('none');
    });

    it('stays logged in when the name cannot be loaded', () => {
      sessionStorage.setItem(TOKEN_KEY, tokenFor('DRIVER'));
      const auth = setup();
      auth.restore();

      http.expectOne('/api/auth/me').flush({}, { status: 503, statusText: 'Service Unavailable' });

      expect(auth.loggedIn()).toBe(true);
      expect(auth.displayName()).toBeNull();
      expect(auth.roleLabel()).toBe('Driver');
    });
  });

  describe('takeSessionState', () => {
    it('notices a token that expired while the page was open', () => {
      vi.useFakeTimers();
      try {
        const auth = setup();
        auth.login('a@b.gr', 'secret123').subscribe();
        http.expectOne('/api/auth/login').flush({ accessToken: tokenFor('DRIVER', 60) });
        http.expectOne('/api/auth/me').flush({ displayName: 'A' });
        expect(auth.takeSessionState()).toBe('active');

        vi.advanceTimersByTime(61_000);

        expect(auth.takeSessionState()).toBe('expired');
        expect(sessionStorage.getItem(TOKEN_KEY)).toBeNull();
        expect(auth.loggedIn()).toBe(false);
      } finally {
        vi.useRealTimers();
      }
    });
  });

  describe('logout', () => {
    it('clears everything, sends no request and later calls carry no token', () => {
      const auth = setup();
      auth.login('a@b.gr', 'secret123').subscribe();
      http.expectOne('/api/auth/login').flush({ accessToken: tokenFor('DRIVER') });
      http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });

      auth.logout();

      http.expectNone(() => true);
      expect(sessionStorage.length).toBe(0);
      expect(auth.token()).toBeNull();
      expect(auth.displayName()).toBeNull();
      expect(auth.role()).toBeNull();
      expect(auth.takeSessionState()).toBe('none');
      expect(navigate).toHaveBeenCalledWith(['/login']);

      TestBed.inject(HttpClient).get('/api/stations').subscribe();
      expect(http.expectOne('/api/stations').request.headers.has('Authorization')).toBe(false);
    });

    it('works even when the next account request would fail', () => {
      const auth = setup();
      auth.login('a@b.gr', 'secret123').subscribe();
      http.expectOne('/api/auth/login').flush({ accessToken: tokenFor('DRIVER') });
      const me = http.expectOne('/api/auth/me');

      auth.logout();
      me.flush({}, { status: 503, statusText: 'Service Unavailable' });

      expect(auth.loggedIn()).toBe(false);
      expect(auth.displayName()).toBeNull();
    });

    it('does not show a name that arrives after the logout', () => {
      const auth = setup();
      auth.login('a@b.gr', 'secret123').subscribe();
      http.expectOne('/api/auth/login').flush({ accessToken: tokenFor('DRIVER') });
      const me = http.expectOne('/api/auth/me');

      auth.logout();
      me.flush({ displayName: 'Eleni P.' });

      expect(auth.displayName()).toBeNull();
    });
  });

  describe('register', () => {
    it('creates the account, then logs in with the same email and password', () => {
      const auth = setup();
      let role: string | null | undefined;

      auth.register('Eleni@Example.com', 'Eleni P.', 'secret123').subscribe((r) => (role = r));

      const register = http.expectOne('/api/auth/register');
      expect(register.request.body).toEqual({
        email: 'Eleni@Example.com',
        password: 'secret123',
        displayName: 'Eleni P.',
      });
      expect(register.request.body).not.toHaveProperty('role');
      expect(register.request.headers.has('Authorization')).toBe(false);
      register.flush({ id: '1' }, { status: 201, statusText: 'Created' });

      const login = http.expectOne('/api/auth/login');
      expect(login.request.body).toEqual({ email: 'Eleni@Example.com', password: 'secret123' });
      login.flush({ accessToken: tokenFor('DRIVER') });
      http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });

      expect(role).toBe('DRIVER');
      expect(auth.loggedIn()).toBe(true);
      expect(navigate).not.toHaveBeenCalled();
    });

    it.each([[503], [401]])(
      'goes to the login screen with a notice when the automatic login answers %s',
      (status) => {
        const auth = setup();
        let role: string | null | undefined;
        auth.register('eleni@example.com', 'Eleni P.', 'secret123').subscribe((r) => (role = r));

        http.expectOne('/api/auth/register').flush({}, { status: 201, statusText: 'Created' });
        http.expectOne('/api/auth/login').flush({}, { status, statusText: 'Error' });

        expect(role).toBeNull();
        expect(sessionStorage.length).toBe(0);
        expect(auth.loggedIn()).toBe(false);
        expect(navigate).toHaveBeenCalledWith(['/login'], {
          queryParams: { reason: 'registered' },
          state: { email: 'eleni@example.com' },
        });
      },
    );

    it('does not try to log in when the account is refused', () => {
      const auth = setup();
      let status: number | undefined;
      auth.register('eleni@example.com', 'Eleni P.', 'secret123').subscribe({ error: (e) => (status = e.status) });

      http.expectOne('/api/auth/register').flush({}, { status: 409, statusText: 'Conflict' });

      expect(status).toBe(409);
      http.expectNone('/api/auth/login');
    });
  });
});
