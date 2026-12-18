import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, provideRouter } from '@angular/router';
import { authInterceptor } from '../auth/auth.interceptor';
import { AuthService, TOKEN_KEY } from '../auth/auth.service';
import { fakeToken, secondsFromNow } from '../../testing/fake-token';
import { App } from '../app';
import { HeaderComponent } from './header.component';

describe('HeaderComponent', () => {
  let http: HttpTestingController;
  let auth: AuthService;
  let navigate: ReturnType<typeof vi.spyOn>;

  const configure = () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: '**', children: [] }]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  };

  const logIn = (role: string) => {
    sessionStorage.setItem(TOKEN_KEY, fakeToken({ role, exp: secondsFromNow(3600) }));
    auth.restore();
  };

  const render = async (): Promise<ComponentFixture<HeaderComponent>> => {
    const fixture = TestBed.createComponent(HeaderComponent);
    await fixture.whenStable();
    return fixture;
  };

  const links = (fixture: ComponentFixture<unknown>) =>
    [...fixture.nativeElement.querySelectorAll('nav a')].map((a) => (a as HTMLElement).textContent?.trim());

  beforeEach(() => {
    sessionStorage.clear();
    configure();
  });

  afterEach(() => http.verify());

  it.each([
    ['DRIVER', 'Driver', ['Map', 'My bookings']],
    ['STATION_ADMIN', 'Station Admin', ['My stations']],
    ['SUPER_ADMIN', 'Super Admin', ['Admin accounts']],
  ])('shows the role label and only the menu of a %s', async (role, label, items) => {
    logIn(role);
    http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
    const fixture = await render();

    expect(fixture.nativeElement.querySelector('.role').textContent).toContain(label);
    expect(links(fixture)).toEqual(items);
  });

  it('shows the name when it arrives', async () => {
    logIn('DRIVER');
    const fixture = await render();
    expect(fixture.nativeElement.querySelector('.name')).toBeNull();

    http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
    await fixture.whenStable();

    const name = fixture.nativeElement.querySelector('.name') as HTMLElement;
    expect(name.textContent).toContain('Eleni P.');
    expect(name.title).toBe('Eleni P.');
  });

  it('shows the role label only and stays logged in when the name cannot be loaded', async () => {
    logIn('DRIVER');
    http.expectOne('/api/auth/me').flush({}, { status: 503, statusText: 'Service Unavailable' });
    const fixture = await render();

    expect(fixture.nativeElement.querySelector('.name')).toBeNull();
    expect(fixture.nativeElement.querySelector('.role').textContent).toContain('Driver');
    expect(auth.loggedIn()).toBe(true);
  });

  it('marks the current page link with aria-current', async () => {
    logIn('DRIVER');
    http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
    await TestBed.inject(Router).navigateByUrl('/bookings');
    const fixture = await render();

    const current = [...fixture.nativeElement.querySelectorAll('nav a')].filter(
      (a) => (a as HTMLElement).getAttribute('aria-current') === 'page',
    );
    expect(current.map((a) => (a as HTMLElement).textContent?.trim())).toEqual(['My bookings']);
  });

  it('has a labelled navigation inside the header', async () => {
    logIn('DRIVER');
    http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
    const fixture = await render();

    expect(fixture.nativeElement.querySelector('header nav[aria-label="Main"]')).not.toBeNull();
  });

  it('logs out with no request and goes to the login screen', async () => {
    logIn('DRIVER');
    http.expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
    const fixture = await render();

    (fixture.nativeElement.querySelector('.logout') as HTMLButtonElement).click();
    await fixture.whenStable();

    http.expectNone(() => true);
    expect(sessionStorage.getItem(TOKEN_KEY)).toBeNull();
    expect(auth.loggedIn()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });
});

describe('App header visibility', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
      ],
    });
  });

  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('shows no header when logged out', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('app-header')).toBeNull();
  });

  it('shows the header after login and removes it after logout', async () => {
    const auth = TestBed.inject(AuthService);
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();

    sessionStorage.setItem(TOKEN_KEY, fakeToken({ role: 'DRIVER', exp: secondsFromNow(3600) }));
    auth.restore();
    TestBed.inject(HttpTestingController).expectOne('/api/auth/me').flush({ displayName: 'Eleni P.' });
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('app-header')).not.toBeNull();

    auth.logout();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('app-header')).toBeNull();
  });
});
