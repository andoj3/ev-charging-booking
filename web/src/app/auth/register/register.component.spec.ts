import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, provideRouter } from '@angular/router';
import { authInterceptor } from '../auth.interceptor';
import { TOKEN_KEY } from '../auth.service';
import { fakeToken, secondsFromNow } from '../../../testing/fake-token';
import { RegisterComponent } from './register.component';

describe('RegisterComponent', () => {
  let fixture: ComponentFixture<RegisterComponent>;
  let http: HttpTestingController;
  let navigateByUrl: ReturnType<typeof vi.spyOn>;
  let navigate: ReturnType<typeof vi.spyOn>;

  const create = async () => {
    TestBed.configureTestingModule({
      imports: [RegisterComponent],
      providers: [
        provideRouter([{ path: '**', children: [] }]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
      ],
    });
    const router = TestBed.inject(Router);
    navigateByUrl = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RegisterComponent);
    await fixture.whenStable();
  };

  const el = (selector: string) => fixture.nativeElement.querySelector(selector) as HTMLElement | null;
  const input = (id: string) => el(`#${id}`) as HTMLInputElement;

  const type = (id: string, value: string) => {
    input(id).value = value;
    input(id).dispatchEvent(new Event('input'));
  };

  const fill = (email = 'Eleni@Example.com', name = 'Eleni P.', password = 'secret123') => {
    type('email', email);
    type('displayName', name);
    type('password', password);
  };

  const submit = async () => {
    (el('button[type=submit]') as HTMLButtonElement).click();
    await fixture.whenStable();
  };

  const answerRegister = async (status: number, body: object = {}) => {
    http.expectOne('/api/auth/register').flush(body, { status, statusText: 'Error' });
    await fixture.whenStable();
  };

  beforeEach(() => sessionStorage.clear());

  afterEach(() => http.verify());

  describe('validation', () => {
    it('sends nothing and names each empty field', async () => {
      await create();
      await submit();

      http.expectNone('/api/auth/register');
      expect(el('#email-error')?.textContent).toContain('Enter your email.');
      expect(el('#displayName-error')?.textContent).toContain('Enter your display name.');
      expect(el('#password-error')?.textContent).toContain('Enter a password.');
      expect(el('#email-error')?.getAttribute('role')).toBe('alert');
      expect(input('email').getAttribute('aria-invalid')).toBe('true');
    });

    it('moves the focus to the first empty field', async () => {
      await create();
      type('email', 'eleni@example.com');
      await submit();
      expect(document.activeElement).toBe(input('displayName'));
    });
  });

  describe('successful sign-up', () => {
    it('sends the values as typed, logs in with them and goes to the map', async () => {
      await create();
      fill();
      await submit();

      const register = http.expectOne('/api/auth/register');
      expect(register.request.body).toEqual({
        email: 'Eleni@Example.com',
        password: 'secret123',
        displayName: 'Eleni P.',
      });
      register.flush({ id: '1' }, { status: 201, statusText: 'Created' });

      const login = http.expectOne('/api/auth/login');
      expect(login.request.body).toEqual({ email: 'Eleni@Example.com', password: 'secret123' });
      login.flush({ accessToken: fakeToken({ role: 'DRIVER', exp: secondsFromNow(3600) }) });
      http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
      await fixture.whenStable();

      expect(navigateByUrl).toHaveBeenCalledWith('/map');
      expect(sessionStorage.getItem(TOKEN_KEY)).not.toBeNull();
    });

    it('leaves the login screen to the service when the automatic login fails', async () => {
      await create();
      fill();
      await submit();
      await answerRegister(201);
      http.expectOne('/api/auth/login').flush({}, { status: 503, statusText: 'Error' });
      await fixture.whenStable();

      expect(navigateByUrl).not.toHaveBeenCalled();
      expect(navigate).toHaveBeenCalledWith(['/login'], {
        queryParams: { reason: 'registered' },
        state: { email: 'Eleni@Example.com' },
      });
      expect(sessionStorage.length).toBe(0);
    });
  });

  describe('refused sign-up', () => {
    it('shows the server message next to each field and keeps what was typed', async () => {
      await create();
      fill('not-an-email', 'Eleni P.', 'short');
      await submit();
      await answerRegister(400, {
        errors: [
          { field: 'email', message: 'Email is not valid' },
          { field: 'password', message: 'Password must be 8 to 64 characters' },
        ],
      });

      expect(el('#email-error')?.textContent).toContain('Email is not valid');
      expect(el('#password-error')?.textContent).toContain('Password must be 8 to 64 characters');
      expect(el('#displayName-error')).toBeNull();
      expect(input('email').value).toBe('not-an-email');
      expect(input('displayName').value).toBe('Eleni P.');
      expect(input('password').value).toBe('short');
      expect(document.activeElement).toBe(input('email'));
    });

    it.each([
      ['no field messages', {}],
      ['an empty list', { errors: [] }],
      ['only unknown fields', { errors: [{ field: 'role', message: 'Nope' }] }],
    ])('shows a general text for a 400 with %s', async (_label, body) => {
      await create();
      fill();
      await submit();
      await answerRegister(400, body);

      expect(el('#form-error')?.textContent).toContain('Please check the details and try again.');
      expect(el('.field-error')).toBeNull();
    });

    it('says the email is taken and offers the login link', async () => {
      await create();
      fill();
      await submit();
      await answerRegister(409);

      expect(el('#email-error')?.textContent).toContain('An account with this email already exists');
      const link = el('#email-error a') as HTMLAnchorElement;
      expect(link.textContent).toContain('Log in instead');
      expect(link.getAttribute('href')).toBe('/login');
      expect(input('email').value).toBe('Eleni@Example.com');
    });

    it.each([[503], [0]])('shows the unavailable text for status %s and keeps the values', async (status) => {
      await create();
      fill();
      await submit();
      if (status === 0) {
        http.expectOne('/api/auth/register').error(new ProgressEvent('error'));
        await fixture.whenStable();
      } else {
        await answerRegister(status);
      }

      expect(el('#form-error')?.textContent).toContain('Sign-up is unavailable right now. Please try again later.');
      expect(input('email').value).toBe('Eleni@Example.com');
      expect(input('password').value).toBe('secret123');
    });

    it('shows a generic text for any other status', async () => {
      await create();
      fill();
      await submit();
      await answerRegister(500);
      expect(el('#form-error')?.textContent).toContain('Something went wrong. Please try again.');
    });

    it('clears an old message when the form is sent again', async () => {
      await create();
      fill();
      await submit();
      await answerRegister(409);

      await submit();
      expect(el('#email-error')).toBeNull();
      http.expectOne('/api/auth/register').flush({}, { status: 503, statusText: 'Error' });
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
      expect(button.textContent).toContain('Creating account…');
      await answerRegister(503);
      expect(button.disabled).toBe(false);
    });
  });

  describe('accessibility basics', () => {
    it('labels every input and sets the right type and autocomplete', async () => {
      await create();

      expect(el('label[for=email]')?.textContent).toContain('Email');
      expect(input('email').type).toBe('email');
      expect(input('email').autocomplete).toBe('email');
      expect(el('label[for=displayName]')?.textContent).toContain('Display name');
      expect(input('displayName').autocomplete).toBe('name');
      expect(el('label[for=password]')?.textContent).toContain('Password');
      expect(input('password').autocomplete).toBe('new-password');
    });

    it('describes the password rules under the field and links them to the input', async () => {
      await create();
      expect(el('#password-hint')?.textContent).toContain('8 to 64 characters, with at least one letter and one digit');
      expect(input('password').getAttribute('aria-describedby')).toContain('password-hint');
    });

    it('has one heading, a main landmark and a link back to login', async () => {
      await create();
      expect(fixture.nativeElement.querySelectorAll('h1').length).toBe(1);
      expect(fixture.nativeElement.querySelectorAll('main').length).toBe(1);
      expect((el('.alt a') as HTMLAnchorElement).getAttribute('href')).toBe('/login');
    });

    it('shows and hides the password with a text button', async () => {
      await create();
      const toggle = el('.toggle') as HTMLButtonElement;
      toggle.click();
      await fixture.whenStable();
      expect(input('password').type).toBe('text');
      expect(toggle.getAttribute('aria-pressed')).toBe('true');
    });
  });
});
