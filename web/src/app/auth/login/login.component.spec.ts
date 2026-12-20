import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, provideRouter } from '@angular/router';
import { authInterceptor } from '../auth.interceptor';
import { TOKEN_KEY } from '../auth.service';
import { fakeToken, secondsFromNow } from '../../../testing/fake-token';
import { ROLE_HOME, ROLES } from '../roles';
import { LoginComponent } from './login.component';

describe('LoginComponent', () => {
  let fixture: ComponentFixture<LoginComponent>;
  let http: HttpTestingController;
  let navigateByUrl: ReturnType<typeof vi.spyOn>;

  const create = async (url = '/login') => {
    TestBed.configureTestingModule({
      imports: [LoginComponent],
      providers: [
        provideRouter([{ path: '**', children: [] }]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
      ],
    });
    const router = TestBed.inject(Router);
    http = TestBed.inject(HttpTestingController);
    await router.navigateByUrl(url);
    navigateByUrl = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    fixture = TestBed.createComponent(LoginComponent);
    await fixture.whenStable();
  };

  const el = (selector: string) => fixture.nativeElement.querySelector(selector) as HTMLElement | null;
  const input = (id: string) => el(`#${id}`) as HTMLInputElement;

  const type = (id: string, value: string) => {
    input(id).value = value;
    input(id).dispatchEvent(new Event('input'));
  };

  const submit = async () => {
    (el('button[type=submit]') as HTMLButtonElement).click();
    await fixture.whenStable();
  };

  const fill = (email = 'eleni@example.com', password = 'secret123') => {
    type('email', email);
    type('password', password);
  };

  const failWith = async (status: number) => {
    http.expectOne('/api/auth/login').flush({}, { status, statusText: 'Error' });
    await fixture.whenStable();
  };

  beforeEach(() => {
    sessionStorage.clear();
    history.replaceState(null, '');
  });

  afterEach(() => http.verify());

  describe('validation', () => {
    it('sends nothing and shows what is missing when the fields are empty', async () => {
      await create();
      await submit();

      http.expectNone('/api/auth/login');
      expect(el('#email-error')?.textContent).toContain('Enter your email.');
      expect(el('#password-error')?.textContent).toContain('Enter your password.');
      expect(el('#email-error')?.getAttribute('role')).toBe('alert');
      expect(input('email').getAttribute('aria-invalid')).toBe('true');
      expect(input('email').getAttribute('aria-describedby')).toBe('email-error');
    });

    it('moves the focus to the first invalid field', async () => {
      await create();
      await submit();
      expect(document.activeElement).toBe(input('email'));

      type('email', 'eleni@example.com');
      await submit();
      expect(document.activeElement).toBe(input('password'));
    });
  });

  describe('login answers', () => {
    it('shows one message for a wrong password, keeps the email and clears the password', async () => {
      await create();
      fill('eleni@example.com', 'wrong-one');
      await submit();
      await failWith(401);

      expect(el('#form-error')?.textContent).toContain('Email or password is incorrect');
      expect(el('#form-error')?.getAttribute('role')).toBe('alert');
      expect(input('email').value).toBe('eleni@example.com');
      expect(input('password').value).toBe('');
      expect(el('.field-error')).toBeNull();
      expect(document.activeElement).toBe(el('#form-error'));
      expect(sessionStorage.length).toBe(0);
    });

    it.each([
      [403, 'This account is disabled. Contact the platform operator.'],
      [503, 'Login is unavailable right now. Please try again later.'],
      [0, 'Login is unavailable right now. Please try again later.'],
      [400, 'Please enter your email and password.'],
      [500, 'Something went wrong. Please try again.'],
    ])('shows the right text for status %s', async (status, text) => {
      await create();
      fill();
      await submit();
      if (status === 0) {
        http.expectOne('/api/auth/login').error(new ProgressEvent('error'));
        await fixture.whenStable();
      } else {
        await failWith(status);
      }

      expect(el('#form-error')?.textContent).toContain(text);
      expect(input('email').value).toBe('eleni@example.com');
    });

    it('clears the password on a disabled account but keeps it when Auth is down', async () => {
      await create();
      fill();
      await submit();
      await failWith(403);
      expect(input('password').value).toBe('');

      fill();
      await submit();
      await failWith(503);
      expect(input('password').value).toBe('secret123');
    });

    it('shows the generic text when a 200 has no usable token', async () => {
      await create();
      fill();
      await submit();
      http.expectOne('/api/auth/login').flush({});
      await fixture.whenStable();

      expect(el('#form-error')?.textContent).toContain('Something went wrong. Please try again.');
      expect(sessionStorage.length).toBe(0);
      expect(navigateByUrl).not.toHaveBeenCalled();
    });

    it.each(ROLES)('goes to the home page of a %s', async (role) => {
      await create();
      fill();
      await submit();
      http
        .expectOne('/api/auth/login')
        .flush({ accessToken: fakeToken({ role, exp: secondsFromNow(3600) }) });
      http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
      await fixture.whenStable();

      expect(navigateByUrl).toHaveBeenCalledWith(ROLE_HOME[role]);
      expect(sessionStorage.getItem(TOKEN_KEY)).not.toBeNull();
    });

    it('does not wait for the name before going home', async () => {
      await create();
      fill();
      await submit();
      http
        .expectOne('/api/auth/login')
        .flush({ accessToken: fakeToken({ role: 'DRIVER', exp: secondsFromNow(3600) }) });
      await fixture.whenStable();

      expect(navigateByUrl).toHaveBeenCalledWith('/map');
      http.expectOne('/api/auth/me');
    });
  });

  describe('while the request runs', () => {
    it('disables the button and sends one request on a double click', async () => {
      await create();
      fill();
      const button = el('button[type=submit]') as HTMLButtonElement;

      button.click();
      button.click();
      await fixture.whenStable();

      expect(button.disabled).toBe(true);
      expect(button.textContent).toContain('Logging in…');
      http.expectOne('/api/auth/login').flush({}, { status: 401, statusText: 'Unauthorized' });
      await fixture.whenStable();
      expect(button.disabled).toBe(false);
      expect(button.textContent).toContain('Log in');
    });

    it('sends one request when the form is submitted twice with Enter', async () => {
      await create();
      fill();
      const form = el('form') as HTMLFormElement;

      form.dispatchEvent(new Event('submit'));
      form.dispatchEvent(new Event('submit'));
      await fixture.whenStable();

      http.expectOne('/api/auth/login').flush({}, { status: 503, statusText: 'Error' });
    });
  });

  describe('notices', () => {
    it.each([
      ['expired', 'Your session has expired. Please log in again.'],
      ['registered', 'Account created. Please log in.'],
    ])('shows the notice for reason %s', async (reason, text) => {
      await create(`/login?reason=${reason}`);
      expect(el('[role=status]')?.textContent).toContain(text);
    });

    it('shows nothing for an unknown reason', async () => {
      await create('/login?reason=<b>hello</b>');
      expect(el('[role=status]')).toBeNull();
    });

    it('shows nothing without a reason', async () => {
      await create();
      expect(el('[role=status]')).toBeNull();
    });
  });

  describe('email handed over from sign-up', () => {
    it('fills the email from the navigation state', async () => {
      history.replaceState({ email: 'new@example.com' }, '');
      await create('/login?reason=registered');
      expect(input('email').value).toBe('new@example.com');
    });

    it('ignores a state that holds something else', async () => {
      history.replaceState({ email: 42 }, '');
      await create();
      expect(input('email').value).toBe('');
    });
  });

  describe('form controls', () => {
    it('shows and hides the password with a text button', async () => {
      await create();
      const toggle = el('.toggle') as HTMLButtonElement;
      expect(input('password').type).toBe('password');
      expect(toggle.textContent?.trim()).toBe('Show');
      expect(toggle.getAttribute('aria-pressed')).toBe('false');

      toggle.click();
      await fixture.whenStable();

      expect(input('password').type).toBe('text');
      expect(toggle.textContent?.trim()).toBe('Hide');
      expect(toggle.getAttribute('aria-pressed')).toBe('true');
    });

    it('opens a short note instead of a reset page', async () => {
      await create();
      const link = [...fixture.nativeElement.querySelectorAll('button')].find(
        (b) => (b as HTMLElement).textContent?.includes('Forgot password?'),
      ) as HTMLButtonElement;
      expect(el('#reset-note')).toBeNull();

      link.click();
      await fixture.whenStable();

      expect(el('#reset-note')?.textContent).toContain("Password reset isn't available yet.");
      expect(link.getAttribute('aria-expanded')).toBe('true');
    });

    it('links to the register screen', async () => {
      await create();
      const link = el('.alt a') as HTMLAnchorElement;
      expect(link.textContent).toContain('Create a driver account');
      expect(link.getAttribute('href')).toBe('/register');
    });
  });

  describe('accessibility basics', () => {
    it('labels every input and sets the right type and autocomplete', async () => {
      await create();

      expect(el('label[for=email]')?.textContent).toContain('Email');
      expect(input('email').type).toBe('email');
      expect(input('email').autocomplete).toBe('username');
      expect(el('label[for=password]')?.textContent).toContain('Password');
      expect(input('password').autocomplete).toBe('current-password');
    });

    it('has one heading and a main landmark', async () => {
      await create();
      expect(fixture.nativeElement.querySelectorAll('h1').length).toBe(1);
      expect(fixture.nativeElement.querySelectorAll('main').length).toBe(1);
    });
  });
});
